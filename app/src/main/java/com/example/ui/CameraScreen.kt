package com.example.ui

import android.Manifest
import android.graphics.PointF
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.camera.CameraPreview
import com.example.pose.DetectedPose
import com.example.pose.PosePoint
import com.example.ui.theme.*
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.isGranted
import com.google.accompanist.permissions.rememberPermissionState

@OptIn(ExperimentalPermissionsApi::class)
@Composable
fun CameraScreen(
    viewModel: MainViewModel,
    onNavigateBack: () -> Unit,
    onNavigateToResults: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cameraPermissionState = rememberPermissionState(Manifest.permission.CAMERA)

    // Trigger starting configuration in ViewModel once opened and automatically request permission if not granted
    LaunchedEffect(Unit) {
        viewModel.startFormCheck()
        if (!cameraPermissionState.status.isGranted) {
            cameraPermissionState.launchPermissionRequest()
        }
    }

    Scaffold(
        containerColor = ObsidianBg,
        modifier = modifier.fillMaxSize()
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (cameraPermissionState.status.isGranted) {
                ActiveCameraWorkspace(
                    viewModel = viewModel,
                    onNavigateBack = onNavigateBack,
                    onNavigateToResults = {
                        viewModel.finishFormCheckSession()
                        onNavigateToResults()
                    }
                )
            } else {
                CameraPermissionRequestScreen(
                    onRequestPermission = { cameraPermissionState.launchPermissionRequest() },
                    onNavigateBack = onNavigateBack
                )
            }
        }
    }
}

@Composable
fun CameraPermissionRequestScreen(
    onRequestPermission: () -> Unit,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(80.dp)
                .background(NeonRuby.copy(alpha = 0.1f), shape = CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.CameraAlt,
                contentDescription = null,
                tint = NeonRuby,
                modifier = Modifier.size(40.dp)
            )
        }

        Spacer(modifier = Modifier.height(24.dp))

        Text(
            text = "Camera Permission Required",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = TextWhite,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = "FormCheck AI uses your phone camera securely on your device to track exercises. No images, videos, or body logs ever leave your device.",
            style = MaterialTheme.typography.bodyMedium,
            color = TextGray,
            textAlign = TextAlign.Center,
            lineHeight = 22.sp
        )

        Spacer(modifier = Modifier.height(32.dp))

        Button(
            onClick = onRequestPermission,
            colors = ButtonDefaults.buttonColors(containerColor = ElectricLime, contentColor = ObsidianBg),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("request_camera_permission_button")
        ) {
            Text("Grant Camera Permission", fontWeight = FontWeight.Bold, fontSize = 16.sp)
        }

        Spacer(modifier = Modifier.height(12.dp))

        TextButton(
            onClick = onNavigateBack,
            colors = ButtonDefaults.textButtonColors(contentColor = TextGray)
        ) {
            Text("Go Back")
        }
    }
}

@OptIn(ExperimentalPermissionsApi::class)
@Composable
fun ActiveCameraWorkspace(
    viewModel: MainViewModel,
    onNavigateBack: () -> Unit,
    onNavigateToResults: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val isFrontCamera by viewModel.isFrontCamera.collectAsState()
    val poseState by viewModel.currentPose.collectAsState()
    val analysisState by viewModel.realtimeAnalysis.collectAsState()

    // Request RECORD_AUDIO so the user can say "save" or "finish" hands-free
    val micPermissionState = rememberPermissionState(Manifest.permission.RECORD_AUDIO)
    LaunchedEffect(Unit) {
        if (!micPermissionState.status.isGranted) {
            micPermissionState.launchPermissionRequest()
        }
    }

    // Continuously listen for hands-free voice commands ("save" / "finish" / "done" / "stop")
    if (micPermissionState.status.isGranted) {
        DisposableEffect(Unit) {
            val voiceCommandListener = com.example.voice.VoiceCommandListener(context) { command ->
                android.util.Log.d("FormCheckAI_Workspace", "Voice Command Detected: '$command'. Automatically completing workout evaluation!")
                onNavigateToResults()
            }
            voiceCommandListener.start()
            onDispose {
                voiceCommandListener.stop()
            }
        }
    }

    // 3-second preparation countdown to let the user position themselves
    var prepCountdownLeft by remember { mutableStateOf(3) }

    LaunchedEffect(Unit) {
        while (prepCountdownLeft > 0) {
            kotlinx.coroutines.delay(1000L)
            prepCountdownLeft--
        }
        // Once preparation done, reset the form check session statistics so they start fresh
        viewModel.startFormCheck()
    }

    // Predefined duration limit (e.g. 40 seconds)
    val limitDurationSeconds = 40
    var sessionTimeLeft by remember { mutableStateOf(limitDurationSeconds) }

    // Session time-limit countdown (starts only after preparation finish)
    LaunchedEffect(prepCountdownLeft) {
        if (prepCountdownLeft <= 0) {
            while (sessionTimeLeft > 0) {
                kotlinx.coroutines.delay(1000L)
                sessionTimeLeft--
            }
            android.util.Log.d("FormCheckAI_Workspace", "Session time limit reached ($limitDurationSeconds seconds). Auto-saving!")
            onNavigateToResults()
        }
    }

    // Inactivity tracking: auto-save if they stop performing squats for 3 seconds after completing at least 1 rep
    val currentRepCount = analysisState?.repCount ?: 0
    val squatState = analysisState?.squatState ?: com.example.analysis.SquatState.UNKNOWN

    var lastActivityTimestamp by remember { mutableStateOf(System.currentTimeMillis()) }

    // Update timestamp whenever they are active in a squat state
    if (squatState == com.example.analysis.SquatState.DESCENDING || 
        squatState == com.example.analysis.SquatState.BOTTOM_OF_SQUAT || 
        squatState == com.example.analysis.SquatState.ASCENDING
    ) {
        lastActivityTimestamp = System.currentTimeMillis()
    }

    // Also update when a completed rep is detected
    LaunchedEffect(currentRepCount) {
        if (currentRepCount > 0) {
            lastActivityTimestamp = System.currentTimeMillis()
        }
    }

    // Live countdown of remaining seconds of inactivity before auto-saving (starts at 3)
    var inactivityCountdownLeft by remember { mutableStateOf(3) }

    // Coroutine to track remaining seconds of inactivity and invoke auto-save (starts only after preparation finish)
    LaunchedEffect(currentRepCount, squatState, lastActivityTimestamp, prepCountdownLeft) {
        if (prepCountdownLeft <= 0 && currentRepCount > 0 && (squatState == com.example.analysis.SquatState.STANDING || squatState == com.example.analysis.SquatState.UNKNOWN)) {
            while (true) {
                val elapsed = System.currentTimeMillis() - lastActivityTimestamp
                val remaining = ((3000L - elapsed) / 1000L).toInt().coerceIn(0, 3)
                inactivityCountdownLeft = remaining
                if (elapsed >= 3000L) {
                    android.util.Log.d("FormCheckAI_Workspace", "Inactivity limit of 3s met. Auto-saving!")
                    onNavigateToResults()
                    break
                }
                kotlinx.coroutines.delay(100L)
            }
        } else {
            inactivityCountdownLeft = 3
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        // 1. Live Camera Preview Feed
        CameraPreview(
            modifier = Modifier.fillMaxSize(),
            isFrontCamera = isFrontCamera,
            onPoseDetected = { pose ->
                viewModel.onFramePoseDetected(pose)
            }
        )

        // 2. Real-time Computer Vision Skeleton Drawing Overlay
        SkeletonOverlay(
            pose = poseState,
            isFrontCamera = isFrontCamera,
            modifier = Modifier.fillMaxSize()
        )

        // 2b. Preparation countdown overlay (drawn only while counting down)
        if (prepCountdownLeft > 0) {
            PreparationCountdownOverlay(
                secondsLeft = prepCountdownLeft,
                modifier = Modifier.fillMaxSize()
            )
        }

        // 3. Top HUD: Back / Flip Lens & Voice Command status badge
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onNavigateBack,
                    modifier = Modifier
                        .background(ObsidianBg.copy(alpha = 0.6f), shape = CircleShape)
                        .testTag("camera_back_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.ArrowBack,
                        contentDescription = "Go Back",
                        tint = TextWhite
                    )
                }

                // Simple Title / Indicator
                Box(
                    modifier = Modifier
                        .background(ObsidianBg.copy(alpha = 0.61f), shape = RoundedCornerShape(20.dp))
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.FiberManualRecord,
                            contentDescription = null,
                            tint = NeonRuby,
                            modifier = Modifier.size(10.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Squat Assessment",
                            fontWeight = FontWeight.Bold,
                            color = TextWhite,
                            fontSize = 12.sp
                        )
                    }
                }

                IconButton(
                    onClick = { viewModel.toggleCamera() },
                    modifier = Modifier
                        .background(ObsidianBg.copy(alpha = 0.6f), shape = CircleShape)
                        .testTag("camera_toggle_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.FlipCameraAndroid,
                        contentDescription = "Toggle Lens",
                        tint = TextWhite
                    )
                }
            }

            // High-end Floating Hands-free Mic Indicator
            if (micPermissionState.status.isGranted) {
                Row(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .background(ObsidianBg.copy(alpha = 0.82f), shape = RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Mic,
                        contentDescription = "Microphone Listening Active",
                        tint = ElectricLime,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Voice Commands Active (Say \"Save\" or \"Finish\")",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextWhite
                    )
                }
            }
        }

        // 4. Center Guidelines Overlay (If no body is in frame)
        AnimatedVisibility(
            visible = analysisState?.hasPerson == false,
            enter = fadeIn() + scaleIn(),
            exit = fadeOut() + scaleOut(),
            modifier = Modifier.align(Alignment.Center)
        ) {
            Box(
                modifier = Modifier
                    .padding(24.dp)
                    .background(ObsidianBg.copy(alpha = 0.85f), shape = RoundedCornerShape(16.dp))
                    .padding(20.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Default.AccessibilityNew,
                        contentDescription = null,
                        tint = HyperCyan,
                        modifier = Modifier.size(48.dp)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Step back so your full body is visible",
                        color = TextWhite,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Position camera to view your entire side profile from hip to ankle.",
                        color = TextGray,
                        fontSize = 12.sp,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            }
        }

        // 5. Bottom HUD Content: Real-time Feedback HUD & Finish Session Button
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            // Live stats display
            if (analysisState != null && analysisState?.hasPerson == true) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Live Rep Gauge
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .background(ObsidianBg.copy(alpha = 0.75f), shape = RoundedCornerShape(12.dp))
                            .padding(12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Reps", fontSize = 10.sp, color = TextMuted)
                            Text(
                                text = "${analysisState?.repCount}",
                                fontSize = 24.sp,
                                fontWeight = FontWeight.Bold,
                                color = ElectricLime
                            )
                        }
                    }

                    // Live Angle gauge
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .background(ObsidianBg.copy(alpha = 0.75f), shape = RoundedCornerShape(12.dp))
                            .padding(12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Knee Angle", fontSize = 10.sp, color = TextMuted)
                            Text(
                                text = "${analysisState?.kneeAngle?.toInt()}°",
                                fontSize = 24.sp,
                                fontWeight = FontWeight.Bold,
                                color = HyperCyan
                            )
                        }
                    }

                    // Live Spine Tilt gauge
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .background(ObsidianBg.copy(alpha = 0.75f), shape = RoundedCornerShape(12.dp))
                            .padding(12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Spine Lean", fontSize = 10.sp, color = TextMuted)
                            Text(
                                text = "${analysisState?.torsoAngle?.toInt()}°",
                                fontSize = 24.sp,
                                fontWeight = FontWeight.Bold,
                                color = if ((analysisState?.torsoAngle ?: 0f) > 38f) NeonRuby else TextWhite
                            )
                        }
                    }
                }
            }

            // Realtime feedback guidance bubble
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ObsidianBg.copy(alpha = 0.85f), shape = RoundedCornerShape(16.dp))
                    .padding(16.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (analysisState?.hasPerson == true) "COACH FEEDBACK" else "WAITING FOR USER",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (analysisState?.hasPerson == true) HyperCyan else TextMuted
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = analysisState?.liveFeedback ?: "Positioning frame...",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextWhite,
                            lineHeight = 18.sp
                        )
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    // Automated Hands-free Progress & Save Monitor
                    Box(
                        modifier = Modifier
                            .testTag("finish_form_check_button")
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (currentRepCount > 0 && inactivityCountdownLeft < 3) NeonRuby.copy(alpha = 0.2f)
                                else CharcoalGray.copy(alpha = 0.5f)
                            )
                            .clickable { onNavigateToResults() }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            if (currentRepCount > 0 && inactivityCountdownLeft < 3) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    val infiniteTransition = rememberInfiniteTransition(label = "inactivity_pulse")
                                    val pulseAlpha by infiniteTransition.animateFloat(
                                        initialValue = 0.3f,
                                        targetValue = 1.0f,
                                        animationSpec = infiniteRepeatable(
                                            animation = tween(850, easing = EaseInOut),
                                            repeatMode = RepeatMode.Reverse
                                        ),
                                        label = "alpha"
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .background(NeonRuby.copy(alpha = pulseAlpha), shape = CircleShape)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Saving in ${inactivityCountdownLeft}s",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        color = NeonRuby
                                    )
                                }
                            } else {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .background(ElectricLime, shape = CircleShape)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "${sessionTimeLeft}s left",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        color = TextWhite
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "Auto Saving",
                                fontSize = 9.sp,
                                color = TextMuted,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SkeletonOverlay(
    pose: DetectedPose?,
    isFrontCamera: Boolean,
    modifier: Modifier = Modifier
) {
    if (pose == null || !pose.isPersonDetected()) return

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        // Helper to solve mirrored coordinates for front-facing camera
        fun getOffset(pt: PosePoint?): Offset? {
            if (pt == null || pt.confidence < 0.35f) return null
            val fx = if (isFrontCamera) 1f - pt.x else pt.x
            return Offset(fx * w, pt.y * h)
        }

        val shoulderL = getOffset(pose.leftShoulder)
        val shoulderR = getOffset(pose.rightShoulder)
        val hipL = getOffset(pose.leftHip)
        val hipR = getOffset(pose.rightHip)
        val kneeL = getOffset(pose.leftKnee)
        val kneeR = getOffset(pose.rightKnee)
        val ankleL = getOffset(pose.leftAnkle)
        val ankleR = getOffset(pose.rightAnkle)

        val neonJointColor = HyperCyan
        val skeletonActiveGreen = EmeraldGreen
        val jointRadius = 8.dp.toPx()

        // Connection structural helper
        fun drawBoneLine(pt1: Offset?, pt2: Offset?, color: Color) {
            if (pt1 != null && pt2 != null) {
                drawLine(
                    color = color,
                    start = pt1,
                    end = pt2,
                    strokeWidth = 6.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
        }

        // Draw structural lines
        // Shoulders
        drawBoneLine(shoulderL, shoulderR, CharcoalGray)
        // Hips
        drawBoneLine(hipL, hipR, CharcoalGray)

        // Left leg
        drawBoneLine(hipL, kneeL, skeletonActiveGreen)
        drawBoneLine(kneeL, ankleL, skeletonActiveGreen)

        // Right leg
        drawBoneLine(hipR, kneeR, skeletonActiveGreen)
        drawBoneLine(kneeR, ankleR, skeletonActiveGreen)

        // Spine links (Shoulder center to Hip center)
        if (shoulderL != null && shoulderR != null && hipL != null && hipR != null) {
            val sc = Offset((shoulderL.x + shoulderR.x) / 2, (shoulderL.y + shoulderR.y) / 2)
            val hc = Offset((hipL.x + hipR.x) / 2, (hipL.y + hipR.y) / 2)
            drawBoneLine(sc, hc, HyperCyan)
        }

        // Draw circles on joints
        listOfNotNull(shoulderL, shoulderR, hipL, hipR, kneeL, kneeR, ankleL, ankleR).forEach { joint ->
            drawCircle(
                color = neonJointColor,
                radius = jointRadius,
                center = joint
            )
            drawCircle(
                color = Color.White,
                radius = jointRadius * 0.4f,
                center = joint
            )
        }
    }
}

@Composable
fun PreparationCountdownOverlay(
    secondsLeft: Int,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBg.copy(alpha = 0.55f)),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(32.dp)
        ) {
            val infiniteTransition = rememberInfiniteTransition(label = "pulse_countdown")
            val scale by infiniteTransition.animateFloat(
                initialValue = 0.9f,
                targetValue = 1.1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(1000, easing = EaseInOut),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "scale"
            )

            Box(
                modifier = Modifier
                    .size(160.dp * scale)
                    .background(ObsidianBg.copy(alpha = 0.85f), shape = CircleShape)
                    .border(3.dp, ElectricLime, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (secondsLeft > 0) "$secondsLeft" else "GO!",
                    style = MaterialTheme.typography.displayLarge.copy(
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 72.sp
                    ),
                    color = ElectricLime
                )
            }

            Spacer(modifier = Modifier.height(32.dp))

            Text(
                text = androidx.compose.ui.res.stringResource(com.example.R.string.prep_countdown_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = TextWhite,
                letterSpacing = 1.5.sp
            )

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = androidx.compose.ui.res.stringResource(com.example.R.string.prep_countdown_desc),
                style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 20.sp),
                color = TextGray,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(0.85f)
            )
        }
    }
}
