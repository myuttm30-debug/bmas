package com.example.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import com.example.data.StorageHealthStatus
import com.google.firebase.Firebase
import com.google.firebase.storage.StorageException
import com.google.firebase.storage.StorageMetadata
import com.google.firebase.storage.storage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.UUID

data class UploadedMediaAsset(
    val downloadUrl: String,
    val storagePath: String,
    val fileName: String,
    val mimeType: String,
    val storageBackend: String
)

/**
 * Super Admin Media Upload Engine backed by Firebase Cloud Storage.
 * - Preserves HD image resolution (direct original upload up to 12 MB, or 4K HD 3840px JPEG 94%).
 * - Supports JPG, PNG, WEBP, and PDF up to 15 MB.
 * - Provides live Firebase Storage bucket health diagnostics.
 * - Automatically falls back to compact Firestore inline data URI only when the Firebase Storage
 *   bucket has not yet been activated in Firebase Console so announcements never break.
 */
object MediaStorageManager {

    const val STORAGE_BUCKET_NAME = "gen-lang-client-0960187539.firebasestorage.app"
    private const val MAX_STORAGE_FILE_BYTES = 15 * 1024 * 1024 // 15 MB HD limit
    private const val DIRECT_HD_PASSTHROUGH_BYTES = 12 * 1024 * 1024 // Preserve exact original up to 12 MB
    private const val MAX_STORAGE_IMAGE_DIM = 3840 // 4K HD ceiling
    private const val MAX_INLINE_IMAGE_DIM = 720
    private const val MAX_INLINE_TOTAL_CHARS_PER_POST = 520_000
    private val ALLOWED_IMAGE_MIME_TYPES = setOf("image/jpeg", "image/jpg", "image/png", "image/webp")
    private const val PDF_MIME_TYPE = "application/pdf"

    suspend fun checkStorageBucketStatus(): StorageHealthStatus = withContext(Dispatchers.IO) {
        try {
            val storage = Firebase.storage
            val bucket = storage.reference.bucket.ifBlank { STORAGE_BUCKET_NAME }
            storage.reference.child("media_gallery").list(1).await()
            StorageHealthStatus(
                isChecking = false,
                isReady = true,
                bucketName = bucket,
                statusTitle = "Firebase Storage সক্রিয় (HD আপলোড প্রস্তুত)",
                detailMessage = "বাকেট $bucket সংযুক্ত আছে। এখন থেকে সকল ছবি ও ডকুমেন্ট সরাসরি হাই-ডেফিনিশন (HD) কোয়ালিটিতে ক্লাউড স্টোরেজে সংরক্ষিত হবে।"
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: StorageException) {
            val code = e.errorCode
            val msg = when (code) {
                StorageException.ERROR_BUCKET_NOT_FOUND,
                StorageException.ERROR_OBJECT_NOT_FOUND,
                StorageException.ERROR_PROJECT_NOT_FOUND ->
                    "Firebase Console-এ এখনো Cloud Storage চালু (Activate) করা হয়নি। Firebase Console > Build > Storage > Get Started চালু করে storage.rules যুক্ত করুন। ততক্ষণ পর্যন্ত ছবিগুলো স্বয়ংক্রিয়ভাবে নিরাপদ ব্যাকআপে সংরক্ষিত হবে।"
                StorageException.ERROR_NOT_AUTHORIZED,
                StorageException.ERROR_NOT_AUTHENTICATED ->
                    "Firebase Storage সিকিউরিটি রুলস আপডেট প্রয়োজন। Firebase Console > Storage > Rules ট্যাবে storage.rules পেস্ট করে Publish করুন।"
                else ->
                    "Firebase Storage যাচাইয়ে সমস্যা (${e.localizedMessage ?: "Code $code"})। ইন্টারনেট ও Firebase Console স্টোরেজ স্ট্যাটাস দেখুন।"
            }
            StorageHealthStatus(
                isChecking = false,
                isReady = false,
                bucketName = STORAGE_BUCKET_NAME,
                statusTitle = "Firebase Storage সক্রিয়করণ প্রয়োজন",
                detailMessage = msg
            )
        } catch (e: Exception) {
            StorageHealthStatus(
                isChecking = false,
                isReady = false,
                bucketName = STORAGE_BUCKET_NAME,
                statusTitle = "Firebase Storage যাচাই করা যায়নি",
                detailMessage = e.localizedMessage ?: "ইন্টারনেট সংযোগ বা Storage কনফিগারেশন পরীক্ষা করুন।"
            )
        }
    }

    suspend fun uploadMediaFiles(
        context: Context,
        uris: List<Uri>,
        folderName: String = "media_gallery",
        postCode: String,
        onProgress: (currentIndex: Int, total: Int, fraction: Float, statusLabel: String) -> Unit = { _, _, _, _ -> }
    ): Result<List<UploadedMediaAsset>> = withContext(Dispatchers.IO) {
        try {
            if (uris.isEmpty()) {
                return@withContext Result.failure(IllegalArgumentException("অনুগ্রহ করে কমপক্ষে একটি ছবি বা ডকুমেন্ট নির্বাচন করুন।"))
            }
            if (uris.size > 6) {
                return@withContext Result.failure(IllegalArgumentException("একসাথে সর্বোচ্চ ৬টি ফাইল আপলোড করা যাবে।"))
            }

            val uploaded = mutableListOf<UploadedMediaAsset>()
            val perInlineBudget = (MAX_INLINE_TOTAL_CHARS_PER_POST / uris.size).coerceAtLeast(120_000)

            uris.forEachIndexed { index, uri ->
                val rawFileName = resolveDisplayName(context, uri)
                val resolvedMime = resolveMimeType(context, uri, rawFileName)
                if (resolvedMime !in ALLOWED_IMAGE_MIME_TYPES && resolvedMime != PDF_MIME_TYPE) {
                    return@withContext Result.failure(
                        IllegalArgumentException("অসমর্থিত ফাইল ফরম্যাট ($rawFileName)। শুধুমাত্র JPG, PNG, WEBP ছবি বা PDF সমর্থিত।")
                    )
                }

                onProgress(
                    index + 1,
                    uris.size,
                    (index.toFloat() / uris.size.toFloat()).coerceIn(0f, 0.95f),
                    "HD ফাইল প্রস্তুত হচ্ছে (${index + 1}/${uris.size})..."
                )

                val rawBytes = readUriBytes(context, uri)
                    ?: return@withContext Result.failure(IllegalArgumentException("নির্বাচিত ফাইলটি ($rawFileName) পড়া যায়নি।"))

                if (rawBytes.isEmpty()) {
                    return@withContext Result.failure(IllegalArgumentException("খালি ফাইল ($rawFileName) আপলোড করা যাবে না।"))
                }
                if (rawBytes.size > MAX_STORAGE_FILE_BYTES && resolvedMime == PDF_MIME_TYPE) {
                    return@withContext Result.failure(IllegalArgumentException("PDF ফাইলটি সর্বোচ্চ ১৫ MB-এর মধ্যে হতে হবে।"))
                }

                val isPdf = resolvedMime == PDF_MIME_TYPE
                val uploadBytes: ByteArray
                val finalMime: String
                if (isPdf) {
                    uploadBytes = rawBytes
                    finalMime = PDF_MIME_TYPE
                } else if (rawBytes.size <= DIRECT_HD_PASSTHROUGH_BYTES && verifyValidImageBytes(rawBytes)) {
                    // Preserve original HD resolution & crispness without unnecessary re-compression
                    uploadBytes = rawBytes
                    finalMime = if (resolvedMime == "image/jpg") "image/jpeg" else resolvedMime
                } else {
                    uploadBytes = compressImageBytesHd(rawBytes, MAX_STORAGE_IMAGE_DIM, quality = 94)
                        ?: return@withContext Result.failure(IllegalArgumentException("ছবিটি ($rawFileName) প্রক্রিয়া করা যায়নি।"))
                    finalMime = "image/jpeg"
                }

                if (uploadBytes.size > MAX_STORAGE_FILE_BYTES) {
                    return@withContext Result.failure(IllegalArgumentException("ফাইলটি ($rawFileName) সর্বোচ্চ ১৫ MB সীমার বেশি।"))
                }

                val safeExt = when (finalMime) {
                    PDF_MIME_TYPE -> "pdf"
                    "image/png" -> "png"
                    "image/webp" -> "webp"
                    else -> "jpg"
                }
                val safePostId = postCode.replace(Regex("[^A-Za-z0-9_-]"), "").ifBlank { "POST" }
                val storagePath = "$folderName/$safePostId/${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}.$safeExt"

                val storageAttempt = uploadBytesToFirebaseStorage(
                    storagePath = storagePath,
                    bytes = uploadBytes,
                    mimeType = finalMime,
                    onFileFraction = { fileFraction ->
                        val overall = ((index + fileFraction) / uris.size.toFloat()).coerceIn(0f, 0.99f)
                        onProgress(
                            index + 1,
                            uris.size,
                            overall,
                            "Firebase Storage HD আপলোড (${index + 1}/${uris.size}) — ${(fileFraction * 100).toInt()}%"
                        )
                    }
                )

                val asset = storageAttempt.fold(
                    onSuccess = { downloadUrl ->
                        UploadedMediaAsset(
                            downloadUrl = downloadUrl,
                            storagePath = storagePath,
                            fileName = rawFileName,
                            mimeType = finalMime,
                            storageBackend = "FIREBASE_STORAGE"
                        )
                    },
                    onFailure = { storageError ->
                        if (isPdf) {
                            return@withContext Result.failure(
                                IllegalStateException(
                                    "PDF ফাইল আপলোডের জন্য Firebase Storage সক্রিয় থাকা প্রয়োজন (${storageError.localizedMessage ?: "Storage error"})।"
                                )
                            )
                        }
                        val inlineDataUri = encodeCompactInlineDataUri(rawBytes, perInlineBudget)
                            ?: return@withContext Result.failure(
                                IllegalStateException(
                                    "ছবি আপলোড ব্যর্থ হয়েছে: ${storageError.localizedMessage ?: "Firebase Storage পাওয়া যায়নি"}"
                                )
                            )
                        UploadedMediaAsset(
                            downloadUrl = inlineDataUri,
                            storagePath = "",
                            fileName = rawFileName,
                            mimeType = "image/jpeg",
                            storageBackend = "FIRESTORE_INLINE_FALLBACK"
                        )
                    }
                )
                uploaded += asset
            }

            onProgress(uris.size, uris.size, 1f, "আপলোড সম্পন্ন!")
            Result.success(uploaded)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Uploads a single member profile photo to Firebase Cloud Storage (`member_photos/`)
     * and falls back automatically to a compact JPEG data URI (<= 95,000 chars) if
     * Storage bucket has not yet been activated in Firebase Console.
     */
    suspend fun uploadMemberProfilePhoto(
        context: Context,
        uri: Uri,
        memberKey: String
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val rawFileName = resolveDisplayName(context, uri)
            val resolvedMime = resolveMimeType(context, uri, rawFileName)
            if (resolvedMime !in ALLOWED_IMAGE_MIME_TYPES) {
                return@withContext Result.failure(
                    IllegalArgumentException("শুধুমাত্র JPG, PNG অথবা WEBP ছবি নির্বাচন করুন।")
                )
            }

            val rawBytes = readUriBytes(context, uri)
                ?: return@withContext Result.failure(IllegalArgumentException("নির্বাচিত ছবিটি পড়া যায়নি।"))
            if (rawBytes.isEmpty()) {
                return@withContext Result.failure(IllegalArgumentException("খালি ছবির ফাইল আপলোড করা যাবে না।"))
            }

            val compressedBytes = compressImageBytesHd(rawBytes, maxDim = 720, quality = 86)
                ?: return@withContext Result.failure(IllegalArgumentException("ছবিটি প্রক্রিয়া করা যায়নি।"))

            val safeKey = memberKey.replace(Regex("[^A-Za-z0-9_-]"), "").ifBlank { "MEM" }
            val storagePath = "member_photos/$safeKey/${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}.jpg"

            val storageAttempt = uploadBytesToFirebaseStorage(
                storagePath = storagePath,
                bytes = compressedBytes,
                mimeType = "image/jpeg",
                onFileFraction = {}
            )

            storageAttempt.fold(
                onSuccess = { url -> Result.success(url) },
                onFailure = { storageError ->
                    val inlineDataUri = encodeCompactInlineDataUri(rawBytes, maxCharBudget = 95_000)
                        ?: return@withContext Result.failure(
                            IllegalStateException(
                                "সদস্যের ছবি আপলোড করা যায়নি: ${storageError.localizedMessage ?: "ছবির আকার অনেক বড়"}"
                            )
                        )
                    Result.success(inlineDataUri)
                }
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Uploads a dynamic Society Logo to Firebase Storage (`society_branding/`) and falls back
     * to a compact inline data-URI (<= 130,000 chars) if Storage bucket is unavailable.
     */
    suspend fun uploadSocietyBrandingLogo(
        context: Context,
        uri: Uri
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val rawFileName = resolveDisplayName(context, uri)
            val resolvedMime = resolveMimeType(context, uri, rawFileName)
            if (resolvedMime !in ALLOWED_IMAGE_MIME_TYPES) {
                return@withContext Result.failure(
                    IllegalArgumentException("শুধুমাত্র JPG, PNG অথবা WEBP লোগো ছবি নির্বাচন করুন।")
                )
            }

            val rawBytes = readUriBytes(context, uri)
                ?: return@withContext Result.failure(IllegalArgumentException("নির্বাচিত লোগো ছবিটি পড়া যায়নি।"))
            if (rawBytes.isEmpty()) {
                return@withContext Result.failure(IllegalArgumentException("খালি ছবির ফাইল আপলোড করা যাবে না।"))
            }

            val compressedBytes = compressImageBytesHd(rawBytes, maxDim = 768, quality = 90)
                ?: return@withContext Result.failure(IllegalArgumentException("লোগো ছবিটি প্রক্রিয়া করা যায়নি।"))

            val storagePath = "society_branding/logo_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}.jpg"
            val storageAttempt = uploadBytesToFirebaseStorage(
                storagePath = storagePath,
                bytes = compressedBytes,
                mimeType = "image/jpeg",
                onFileFraction = {}
            )

            storageAttempt.fold(
                onSuccess = { url -> Result.success(url) },
                onFailure = { storageError ->
                    val inlineDataUri = encodeCompactInlineDataUri(rawBytes, maxCharBudget = 130_000)
                        ?: return@withContext Result.failure(
                            IllegalStateException(
                                "লোগো আপলোড করা যায়নি: ${storageError.localizedMessage ?: "ছবির আকার অনেক বড়"}"
                            )
                        )
                    Result.success(inlineDataUri)
                }
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Uploads an optional FDR Offer banner image to Firebase Storage (`announcement_media/fdr_offers/`)
     * and falls back cleanly to a compact inline data-URI (<= 130,000 chars) if Storage is unactivated.
     */
    suspend fun uploadFdrOfferBanner(
        context: Context,
        uri: Uri,
        offerCode: String
    ): Result<UploadedMediaAsset> = withContext(Dispatchers.IO) {
        try {
            val rawFileName = resolveDisplayName(context, uri)
            val resolvedMime = resolveMimeType(context, uri, rawFileName)
            if (resolvedMime !in ALLOWED_IMAGE_MIME_TYPES) {
                return@withContext Result.failure(
                    IllegalArgumentException("শুধুমাত্র JPG, PNG অথবা WEBP ব্যানার ছবি নির্বাচন করুন।")
                )
            }
            val rawBytes = readUriBytes(context, uri)
                ?: return@withContext Result.failure(IllegalArgumentException("নির্বাচিত ব্যানার ছবিটি পড়া যায়নি।"))
            if (rawBytes.isEmpty()) {
                return@withContext Result.failure(IllegalArgumentException("খালি ছবির ফাইল ব্যবহার করা যাবে না।"))
            }

            val compressedBytes = compressImageBytesHd(rawBytes, maxDim = 1440, quality = 90)
                ?: return@withContext Result.failure(IllegalArgumentException("ব্যানার ছবিটি প্রক্রিয়া করা যায়নি।"))
            val safeCode = offerCode.replace(Regex("[^A-Za-z0-9_-]"), "").ifBlank { "OFFER" }
            val storagePath = "announcement_media/fdr_offers/$safeCode/${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}.jpg"

            val storageAttempt = uploadBytesToFirebaseStorage(
                storagePath = storagePath,
                bytes = compressedBytes,
                mimeType = "image/jpeg",
                onFileFraction = {}
            )

            storageAttempt.fold(
                onSuccess = { url ->
                    Result.success(
                        UploadedMediaAsset(
                            downloadUrl = url,
                            storagePath = storagePath,
                            fileName = rawFileName,
                            mimeType = "image/jpeg",
                            storageBackend = "FIREBASE_STORAGE"
                        )
                    )
                },
                onFailure = { storageError ->
                    val inlineDataUri = encodeCompactInlineDataUri(rawBytes, maxCharBudget = 130_000)
                        ?: return@withContext Result.failure(
                            IllegalStateException(
                                "অফার ব্যানার আপলোড করা যায়নি: ${storageError.localizedMessage ?: "ছবির আকার অনেক বড়"}"
                            )
                        )
                    Result.success(
                        UploadedMediaAsset(
                            downloadUrl = inlineDataUri,
                            storagePath = "",
                            fileName = rawFileName,
                            mimeType = "image/jpeg",
                            storageBackend = "FIRESTORE_INLINE_FALLBACK"
                        )
                    )
                }
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun encodeInlineProofOrNomineePhoto(
        context: Context,
        uri: Uri,
        maxCharBudget: Int = 115_000
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val rawFileName = resolveDisplayName(context, uri)
            val resolvedMime = resolveMimeType(context, uri, rawFileName)
            if (resolvedMime !in ALLOWED_IMAGE_MIME_TYPES) {
                return@withContext Result.failure(
                    IllegalArgumentException("শুধুমাত্র JPG, PNG অথবা WEBP ছবি নির্বাচন করুন।")
                )
            }
            val rawBytes = readUriBytes(context, uri)
                ?: return@withContext Result.failure(IllegalArgumentException("নির্বাচিত ছবিটি পড়া যায়নি।"))
            if (rawBytes.isEmpty()) {
                return@withContext Result.failure(IllegalArgumentException("খালি ছবির ফাইল ব্যবহার করা যাবে না।"))
            }
            val inlineDataUri = encodeCompactInlineDataUri(rawBytes, maxCharBudget = maxCharBudget)
                ?: return@withContext Result.failure(
                    IllegalArgumentException("ছবিটি অনুমোদিত আকারের মধ্যে সংকুচিত করা যায়নি। অনুগ্রহ করে ছোট ছবি নির্বাচন করুন।")
                )
            Result.success(inlineDataUri)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteStoragePaths(paths: List<String>) = withContext(Dispatchers.IO) {
        val validPaths = paths.map { it.trim() }.filter { it.isNotBlank() }
        if (validPaths.isEmpty()) return@withContext
        val storageRef = runCatching { Firebase.storage.reference }.getOrNull() ?: return@withContext
        validPaths.forEach { path ->
            runCatching { storageRef.child(path).delete().await() }
        }
    }

    private suspend fun uploadBytesToFirebaseStorage(
        storagePath: String,
        bytes: ByteArray,
        mimeType: String,
        onFileFraction: (Float) -> Unit
    ): Result<String> {
        return try {
            val ref = Firebase.storage.reference.child(storagePath)
            val metadata = StorageMetadata.Builder()
                .setContentType(mimeType)
                .setCacheControl("public, max-age=604800")
                .build()
            val task = ref.putBytes(bytes, metadata)
            task.addOnProgressListener { snap ->
                val total = snap.totalByteCount
                if (total > 0L) {
                    val frac = (snap.bytesTransferred.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                    onFileFraction(frac)
                }
            }
            task.await()
            val downloadUrl = ref.downloadUrl.await().toString()
            Result.success(downloadUrl)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun readUriBytes(context: Context, uri: Uri): ByteArray? {
        return try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                val out = ByteArrayOutputStream()
                val buffer = ByteArray(16_384)
                var total = 0
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    total += read
                    if (total > MAX_STORAGE_FILE_BYTES * 2) {
                        throw IllegalArgumentException("ফাইলটি অনেক বড় (সর্বোচ্চ ১৫ MB)।")
                    }
                    out.write(buffer, 0, read)
                }
                out.toByteArray()
            }
        } catch (e: IllegalArgumentException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    private fun verifyValidImageBytes(bytes: ByteArray): Boolean {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            bounds.outWidth > 0 && bounds.outHeight > 0
        } catch (_: Exception) {
            false
        }
    }

    private fun resolveDisplayName(context: Context, uri: Uri): String {
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx)?.takeIf { it.isNotBlank() } else null
                } else null
            }
        } catch (_: Exception) {
            null
        } ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() } ?: "media_${System.currentTimeMillis()}.jpg"
    }

    private fun resolveMimeType(context: Context, uri: Uri, fileName: String): String {
        val resolverMime = runCatching { context.contentResolver.getType(uri) }.getOrNull()?.lowercase()?.trim()
        if (!resolverMime.isNullOrBlank()) return resolverMime
        val lower = fileName.lowercase()
        return when {
            lower.endsWith(".pdf") -> PDF_MIME_TYPE
            lower.endsWith(".png") -> "image/png"
            lower.endsWith(".webp") -> "image/webp"
            lower.endsWith(".jpg") || lower.endsWith(".jpeg") -> "image/jpeg"
            else -> "image/jpeg"
        }
    }

    private fun compressImageBytesHd(rawBytes: ByteArray, maxDim: Int, quality: Int): ByteArray? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            var sampleSize = 1
            while ((bounds.outWidth / sampleSize) > maxDim * 2 || (bounds.outHeight / sampleSize) > maxDim * 2) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts) ?: return null

            val scaled = scaleBitmapIfNeeded(decoded, maxDim)
            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(50, 98), out)
            if (scaled !== decoded) scaled.recycle()
            decoded.recycle()
            out.toByteArray()
        } catch (_: Exception) {
            null
        }
    }

    private fun encodeCompactInlineDataUri(rawBytes: ByteArray, maxCharBudget: Int): String? {
        var dim = MAX_INLINE_IMAGE_DIM
        var quality = 78
        repeat(5) {
            val compressed = compressImageBytesHd(rawBytes, dim, quality) ?: return null
            val b64 = Base64.encodeToString(compressed, Base64.NO_WRAP)
            val dataUri = "data:image/jpeg;base64,$b64"
            if (dataUri.length <= maxCharBudget) {
                return dataUri
            }
            dim = (dim * 0.78f).toInt().coerceAtLeast(320)
            quality = (quality - 10).coerceAtLeast(45)
        }
        return null
    }

    private fun scaleBitmapIfNeeded(bitmap: Bitmap, maxDim: Int): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= maxDim && h <= maxDim) return bitmap
        val ratio = maxDim.toFloat() / maxOf(w, h).toFloat()
        val newW = (w * ratio).toInt().coerceAtLeast(1)
        val newH = (h * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, newW, newH, true)
    }
}
