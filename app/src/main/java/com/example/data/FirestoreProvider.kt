package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.PersistentCacheSettings
import com.google.firebase.firestore.firestoreSettings
import java.util.concurrent.ConcurrentHashMap

/**
 * Centralized Firestore instance provider enforcing generous persistent local disk cache
 * (100 MB) so offline/cached snapshots survive app restarts and dramatically reduce server reads.
 */
object FirestoreProvider {

    private const val DISK_CACHE_SIZE_BYTES = 100L * 1024L * 1024L
    private val configuredDbIds = ConcurrentHashMap.newKeySet<String>()

    fun getDatabase(context: Context): FirebaseFirestore {
        val dbId = context.applicationContext.getString(R.string.firestore_database_id)
        return getDatabase(dbId)
    }

    fun getDatabase(databaseId: String): FirebaseFirestore {
        val cleanId = databaseId.trim().ifBlank { "(default)" }
        val db = FirebaseFirestore.getInstance(cleanId)
        if (configuredDbIds.add(cleanId)) {
            runCatching {
                val settings = firestoreSettings {
                    setLocalCacheSettings(
                        PersistentCacheSettings.newBuilder()
                            .setSizeBytes(DISK_CACHE_SIZE_BYTES)
                            .build()
                    )
                }
                db.firestoreSettings = settings
            }
        }
        return db
    }
}
