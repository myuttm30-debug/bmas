package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.LoadingStageState
import com.example.ui.theme.SomitiAmberPrimary
import com.example.ui.theme.SomitiBlueBright
import com.example.ui.theme.SomitiBlueDeep
import com.example.ui.theme.SomitiBluePrimary
import com.example.ui.theme.SomitiGreenLight
import com.example.ui.theme.SomitiGreenPrimary
import com.example.ui.theme.SomitiRedError
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private data class ParticleSpec(
    val xFraction: Float,
    val baseYFraction: Float,
    val radiusDp: Float,
    val speed: Float,
    val phase: Float,
    val isGold: Boolean
)

private val AmbientParticles = listOf(
    ParticleSpec(0.10f, 0.85f, 3.0f, 0.70f, 0.0f, false),
    ParticleSpec(0.22f, 0.65f, 2.2f, 0.90f, 1.1f, true),
    ParticleSpec(0.35f, 0.92f, 3.6f, 0.55f, 2.0f, false),
    ParticleSpec(0.48f, 0.74f, 2.0f, 1.05f, 0.7f, false),
    ParticleSpec(0.62f, 0.88f, 2.8f, 0.80f, 3.2f, true),
    ParticleSpec(0.76f, 0.70f, 3.4f, 0.65f, 1.8f, false),
    ParticleSpec(0.88f, 0.82f, 2.4f, 0.95f, 4.1f, true),
    ParticleSpec(0.16f, 0.35f, 2.0f, 0.75f, 2.6f, true),
    ParticleSpec(0.84f, 0.30f, 2.6f, 0.85f, 5.0f, false),
    ParticleSpec(0.30f, 0.22f, 1.8f, 1.10f, 3.8f, false),
    ParticleSpec(0.70f, 0.25f, 2.2f, 0.78f, 0.4f, true),
    ParticleSpec(0.54f, 0.45f, 1.9f, 0.88f, 2.2f, false)
)

/**
 * Premium Financial Cooperative Loading & Error Screen for "বন্ধু মহল আস্থা সমিতি".
 *
 * Features:
 * - Animated deep cooperative gradient backdrop with soft ambient lighting glows
 * - Lightweight Canvas floating particles (smooth 60fps even on low-end Android devices)
 * - Glassmorphism center card with full responsive layout across phones, foldables, and tablets
 * - Animated logo (fade-in, spring zoom-in, gentle floating motion, glowing halo ring)
 * - Full unclipped company name display ("বন্ধু মহল আস্থা সমিতি") with zero ellipsis
 * - Honest real-time loading stage progress & smooth fade/slide text transitions
 * - Graceful Offline notice and Network Error + Retry + Sign-Out controls
 */
@Composable
fun PremiumLoadingScreen(
    societyNameBn: String = "বন্ধু মহল আস্থা সমিতি",
    societyNameEn: String = "Bondhu Mohol Astha Somiti",
    logoUri: String = "",
    loadingStage: LoadingStageState = LoadingStageState(),
    isOnline: Boolean = true,
    signedInEmail: String = "",
    errorMessage: String? = null,
    onRetry: (() -> Unit)? = null,
    onSignOut: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    // Entry fade-in & zoom-in animation
    var entered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { entered = true }

    val entryAlpha by animateFloatAsState(
        targetValue = if (entered) 1f else 0f,
        animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing),
        label = "loading_entry_alpha"
    )
    val logoScale by animateFloatAsState(
        targetValue = if (entered) 1f else 0.82f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "logo_zoom_in"
    )

    // Real loading progress bar animation (driven strictly by actual ViewModel stage)
    val animatedProgress by animateFloatAsState(
        targetValue = loadingStage.progress.coerceIn(0.08f, 1f),
        animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing),
        label = "real_loading_progress"
    )

    // Smooth lightweight infinite transitions
    val infinite = rememberInfiniteTransition(label = "premium_loading_infinite")
    val gradientShift by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 7500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "gradient_shift"
    )
    val floatOffsetDp by infinite.animateFloat(
        initialValue = -5f,
        targetValue = 5f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "logo_float"
    )
    val glowPulse by infinite.animateFloat(
        initialValue = 0.55f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "logo_glow_pulse"
    )
    val ringRotation by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 6000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "halo_rotation"
    )
    val particleClock by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 12000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "particle_clock"
    )

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .testTag("premium_loading_screen")
    ) {
        val isCompactScreen = maxWidth < 360.dp

        // 1. Animated Multi-Layer Gradient Background + Soft Lighting + Floating Particles
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            // Rich Cooperative Deep Royal Navy -> Cobalt Blue -> Midnight Slate gradient
            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color(0xFF061539),
                        SomitiBlueDeep,
                        Color(0xFF103482),
                        Color(0xFF0A2458)
                    ),
                    start = Offset(w * (0.1f + 0.25f * gradientShift), 0f),
                    end = Offset(w * (0.9f - 0.25f * gradientShift), h)
                )
            )

            // Soft top-left sky blue ambient glow
            val skyCenter = Offset(
                x = w * (0.18f + 0.14f * gradientShift),
                y = h * (0.18f + 0.06f * gradientShift)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        com.example.ui.theme.SomitiSkyLight.copy(alpha = 0.22f * glowPulse),
                        SomitiBluePrimary.copy(alpha = 0.10f),
                        Color.Transparent
                    ),
                    center = skyCenter,
                    radius = maxOf(w, h) * 0.48f
                ),
                center = skyCenter,
                radius = maxOf(w, h) * 0.48f
            )

            // Soft bottom-right warm gold/sky ambient glow
            val goldCenter = Offset(
                x = w * (0.84f - 0.14f * gradientShift),
                y = h * (0.82f - 0.08f * gradientShift)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        SomitiAmberPrimary.copy(alpha = 0.17f * glowPulse),
                        SomitiBlueBright.copy(alpha = 0.10f),
                        Color.Transparent
                    ),
                    center = goldCenter,
                    radius = maxOf(w, h) * 0.45f
                ),
                center = goldCenter,
                radius = maxOf(w, h) * 0.45f
            )

            // Subtle floating particles
            val twoPi = (2.0 * PI).toFloat()
            AmbientParticles.forEach { p ->
                val progressY = (p.baseYFraction - particleClock * p.speed + 10f) % 1f
                val swayX = sin((particleClock * twoPi * p.speed) + p.phase) * 14.dp.toPx()
                val px = (p.xFraction * w + swayX).coerceIn(0f, w)
                val py = progressY * h
                val edgeFade = (sin(progressY * PI.toFloat())).coerceIn(0f, 1f)
                val color = if (p.isGold) {
                    Color(0xFFFDE68A).copy(alpha = 0.34f * edgeFade)
                } else {
                    Color(0xFFA7F3D0).copy(alpha = 0.30f * edgeFade)
                }
                drawCircle(
                    color = color,
                    radius = p.radiusDp.dp.toPx(),
                    center = Offset(px, py)
                )
            }
        }

        // 2. Centered Responsive Glassmorphism Card
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = if (isCompactScreen) 16.dp else 24.dp, vertical = 28.dp)
                .alpha(entryAlpha),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 460.dp)
                    .shadow(
                        elevation = 24.dp,
                        shape = RoundedCornerShape(30.dp),
                        ambientColor = Color.Black.copy(alpha = 0.45f),
                        spotColor = SomitiBluePrimary.copy(alpha = 0.28f)
                    )
                    .clip(RoundedCornerShape(30.dp))
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.14f),
                                Color.White.copy(alpha = 0.07f)
                            )
                        )
                    )
                    .border(
                        width = 1.2.dp,
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.36f),
                                com.example.ui.theme.SomitiSkyLight.copy(alpha = 0.28f),
                                Color(0xFFBAE6FD).copy(alpha = 0.28f)
                            )
                        ),
                        shape = RoundedCornerShape(30.dp)
                    )
                    .padding(horizontal = if (isCompactScreen) 20.dp else 28.dp, vertical = 32.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    // Animated Logo with Glowing Halo & Floating Effect
                    Box(
                        modifier = Modifier
                            .size(if (isCompactScreen) 114.dp else 128.dp)
                            .graphicsLayer {
                                scaleX = logoScale
                                scaleY = logoScale
                                translationY = floatOffsetDp.dp.toPx()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        // Outer soft glow & rotating metallic arc
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val center = Offset(size.width / 2f, size.height / 2f)
                            val radius = size.minDimension / 2f

                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(
                                        com.example.ui.theme.SomitiSkyLight.copy(alpha = 0.34f * glowPulse),
                                        SomitiBlueBright.copy(alpha = 0.14f * glowPulse),
                                        Color.Transparent
                                    ),
                                    center = center,
                                    radius = radius
                                ),
                                center = center,
                                radius = radius
                            )

                            val ringInset = 6.dp.toPx()
                            val arcSize = androidx.compose.ui.geometry.Size(
                                size.width - ringInset * 2,
                                size.height - ringInset * 2
                            )
                            val topLeft = Offset(ringInset, ringInset)
                            drawArc(
                                color = Color.White.copy(alpha = 0.14f),
                                startAngle = 0f,
                                sweepAngle = 360f,
                                useCenter = false,
                                topLeft = topLeft,
                                size = arcSize,
                                style = Stroke(width = 2.dp.toPx())
                            )
                            if (errorMessage == null) {
                                drawArc(
                                    brush = Brush.sweepGradient(
                                        colors = listOf(
                                            Color.Transparent,
                                            SomitiGreenLight,
                                            Color(0xFFFDE68A),
                                            Color.Transparent
                                        )
                                    ),
                                    startAngle = ringRotation,
                                    sweepAngle = 150f,
                                    useCenter = false,
                                    topLeft = topLeft,
                                    size = arcSize,
                                    style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                                )
                            }
                        }

                        // Frosted circular emblem container
                        Box(
                            modifier = Modifier
                                .size(if (isCompactScreen) 82.dp else 92.dp)
                                .shadow(12.dp, CircleShape, spotColor = Color.Black.copy(alpha = 0.4f))
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.96f))
                                .border(2.dp, Color.White.copy(alpha = 0.7f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            if (logoUri.isNotBlank()) {
                                AsyncImage(
                                    model = logoUri,
                                    contentDescription = societyNameBn,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(CircleShape)
                                )
                            } else {
                                Image(
                                    painter = painterResource(id = R.drawable.app_icon_astha_1795095652104),
                                    contentDescription = societyNameBn,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(CircleShape)
                                )
                            }
                        }
                    }

                    // Full Company Name Display (NEVER truncated with "...")
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FullCompanyNameText(
                            name = societyNameBn.ifBlank { "বন্ধু মহল আস্থা সমিতি" },
                            style = if (isCompactScreen) {
                                MaterialTheme.typography.headlineSmall.copy(lineHeight = 28.sp)
                            } else {
                                MaterialTheme.typography.headlineMedium.copy(lineHeight = 32.sp)
                            },
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("loading_full_company_name")
                        )

                        FullCompanyNameText(
                            name = societyNameEn.ifBlank { "Bondhu Mohol Astha Somiti" },
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Medium,
                            color = Color(0xFFD1FAE5).copy(alpha = 0.92f),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    // Offline status chip if currently offline
                    if (!isOnline) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = SomitiAmberPrimary.copy(alpha = 0.24f),
                            modifier = Modifier.border(
                                width = 1.dp,
                                color = Color(0xFFFDE68A).copy(alpha = 0.45f),
                                shape = RoundedCornerShape(50)
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CloudOff,
                                    contentDescription = null,
                                    tint = Color(0xFFFDE68A),
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "অফলাইন মোড — সংরক্ষিত ক্যাশ ডেটা যাচাই হচ্ছে",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFFFEF3C7),
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }

                    if (errorMessage != null) {
                        // Error & Retry Section inside the glass card
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = SomitiRedError.copy(alpha = 0.20f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(
                                    width = 1.dp,
                                    color = Color(0xFFFCA5A5).copy(alpha = 0.45f),
                                    shape = RoundedCornerShape(18.dp)
                                )
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ErrorOutline,
                                    contentDescription = "ত্রুটি",
                                    tint = Color(0xFFFECACA),
                                    modifier = Modifier.size(30.dp)
                                )
                                Text(
                                    text = "তথ্য লোড করতে সমস্যা হয়েছে",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    textAlign = TextAlign.Center
                                )
                                if (signedInEmail.isNotBlank()) {
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = SomitiGreenPrimary.copy(alpha = 0.24f),
                                        modifier = Modifier.border(
                                            width = 1.dp,
                                            color = SomitiGreenLight.copy(alpha = 0.45f),
                                            shape = RoundedCornerShape(50)
                                        )
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.VerifiedUser,
                                                contentDescription = null,
                                                tint = Color(0xFFA7F3D0),
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = "Google সাইন-ইন সম্পন্ন: $signedInEmail",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color(0xFFD1FAE5),
                                                textAlign = TextAlign.Center
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = errorMessage,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.88f),
                                    textAlign = TextAlign.Center
                                )
                            }
                        }

                        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                            val showSideBySide = maxWidth >= 300.dp || onRetry == null || onSignOut == null
                            if (showSideBySide) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (onRetry != null) {
                                        Button(
                                            onClick = onRetry,
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = SomitiBluePrimary,
                                                contentColor = Color.White
                                            ),
                                            shape = RoundedCornerShape(14.dp),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                            modifier = Modifier
                                                .weight(1.35f)
                                                .heightIn(min = 48.dp)
                                                .testTag("loading_retry_button")
                                        ) {
                                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                text = "আবার চেষ্টা করুন",
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }
                                    if (onSignOut != null) {
                                        OutlinedButton(
                                            onClick = onSignOut,
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                                            shape = RoundedCornerShape(14.dp),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                            modifier = Modifier
                                                .weight(0.95f)
                                                .heightIn(min = 48.dp)
                                                .testTag("loading_signout_button")
                                        ) {
                                            Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("লগআউট", maxLines = 1, softWrap = false)
                                        }
                                    }
                                }
                            } else {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    onRetry?.let { retryAction ->
                                        Button(
                                            onClick = retryAction,
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = SomitiBluePrimary,
                                                contentColor = Color.White
                                            ),
                                            shape = RoundedCornerShape(14.dp),
                                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 48.dp)
                                                .testTag("loading_retry_button")
                                        ) {
                                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(8.dp))
                                            Text(
                                                text = "আবার চেষ্টা করুন",
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }
                                    onSignOut?.let { signOutAction ->
                                        OutlinedButton(
                                            onClick = signOutAction,
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                                            shape = RoundedCornerShape(14.dp),
                                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 48.dp)
                                                .testTag("loading_signout_button")
                                        ) {
                                            Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("লগআউট", maxLines = 1, softWrap = false)
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        // Animated Stage Text (Fade-In + Slide-Up Transition)
                        AnimatedContent(
                            targetState = loadingStage,
                            transitionSpec = {
                                (fadeIn(animationSpec = tween(320)) +
                                    slideInVertically(animationSpec = tween(320)) { it / 3 }) togetherWith
                                    (fadeOut(animationSpec = tween(220)) +
                                        slideOutVertically(animationSpec = tween(220)) { -it / 3 })
                            },
                            label = "loading_stage_text"
                        ) { stage ->
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = stage.titleBn,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Text(
                                    text = stage.subtitleEn,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.76f),
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }

                        // Smooth Gradient Progress Bar + Circular Indicator
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(7.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(Color.White.copy(alpha = 0.16f))
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(animatedProgress)
                                        .height(7.dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(
                                            Brush.horizontalGradient(
                                                colors = listOf(
                                                    SomitiBluePrimary,
                                                    com.example.ui.theme.SomitiSkyBlue,
                                                    com.example.ui.theme.SomitiSkyLight
                                                )
                                            )
                                        )
                                )
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.2.dp,
                                    color = SomitiGreenLight,
                                    trackColor = Color.White.copy(alpha = 0.16f)
                                )
                                Text(
                                    text = "নিরাপদ ক্লাউড সংযোগ সক্রিয়",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.78f)
                                )
                            }
                        }
                    }

                    // Trust Footer Badge
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(top = 4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VerifiedUser,
                            contentDescription = null,
                            tint = SomitiGreenLight.copy(alpha = 0.85f),
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "আস্থা ও বিশ্বাসের ডিজিটাল সমবায় ব্যবস্থাপনা",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.68f),
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }
}
