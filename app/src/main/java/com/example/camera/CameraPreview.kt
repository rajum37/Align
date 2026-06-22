package com.example.camera

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.example.R
import com.example.pose.DetectedPose
import com.example.ui.theme.*
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

@Composable
fun CameraPreview(
    modifier: Modifier = Modifier,
    isFrontCamera: Boolean = true,
    onPoseDetected: (DetectedPose?) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var initializationError by remember { mutableStateOf<String?>(null) }
    var retryCount by remember { mutableStateOf(0) }

    Log.d("FormCheckAI_Camera", "CameraPreview Composable rendered. isFrontCamera = $isFrontCamera, retryCount = $retryCount")

    val cameraProviderFuture = remember { 
        Log.d("FormCheckAI_Camera", "Retrieving ProcessCameraProvider instance...")
        ProcessCameraProvider.getInstance(context) 
    }
    val cameraExecutor: ExecutorService = remember { 
        Log.d("FormCheckAI_Camera", "Creating single thread executor for camera analysis...")
        Executors.newSingleThreadExecutor() 
    }

    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        if (initializationError == null) {
            AndroidView(
                factory = { previewView },
                modifier = Modifier.fillMaxSize()
            ) { view ->
                // Consume retryCount to trigger recomposition/re-evaluation on change
                val currentRetry = retryCount
                Log.d("FormCheckAI_Camera", "AndroidView factory/update block triggered. Retry trace count: $currentRetry")
                
                cameraProviderFuture.addListener({
                    try {
                        Log.d("FormCheckAI_Camera", "cameraProviderFuture listener execution started.")
                        
                        // Double check camera permission in context
                        val permissionCheck = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA)
                        if (permissionCheck != PackageManager.PERMISSION_GRANTED) {
                            Log.e("FormCheckAI_Camera", "Camera permission is NOT GRANTED inside CameraPreview binding block!")
                            initializationError = context.getString(R.string.camera_init_failed_desc)
                            return@addListener
                        } else {
                            Log.d("FormCheckAI_Camera", "Camera permission is GRANTED inside CameraPreview binding block.")
                        }

                        val cameraProvider = cameraProviderFuture.get()
                        Log.d("FormCheckAI_Camera", "Successfully retrieved ProcessCameraProvider from Future.")

                        // Check camera availability and fall back if necessary
                        var cameraSelector = if (isFrontCamera) {
                            CameraSelector.DEFAULT_FRONT_CAMERA
                        } else {
                            CameraSelector.DEFAULT_BACK_CAMERA
                        }

                        if (!cameraProvider.hasCamera(cameraSelector)) {
                            Log.w("FormCheckAI_Camera", "Requested CameraSelector not supported on this device. Trying to fall back to the alternate lens...")
                            cameraSelector = if (isFrontCamera) {
                                CameraSelector.DEFAULT_BACK_CAMERA
                            } else {
                                CameraSelector.DEFAULT_FRONT_CAMERA
                            }
                        }

                        if (!cameraProvider.hasCamera(cameraSelector)) {
                            Log.e("FormCheckAI_Camera", "CRITICAL: No front-facing or back-facing camera is available on this device!")
                            initializationError = context.getString(R.string.camera_init_failed_desc)
                            return@addListener
                        } else {
                            Log.d("FormCheckAI_Camera", "Final CameraSelector chosen successfully: ${if (cameraSelector == CameraSelector.DEFAULT_FRONT_CAMERA) "FRONT" else "BACK"}")
                        }

                        val preview = Preview.Builder().build().apply {
                            surfaceProvider = view.surfaceProvider
                        }

                        val imageAnalysis = ImageAnalysis.Builder()
                            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                            .build()
                            .also { analysis ->
                                analysis.setAnalyzer(
                                    cameraExecutor,
                                    PoseImageAnalyzer { pose ->
                                        if (pose != null) {
                                            Log.v("FormCheckAI_Camera", "Pose detected! Overall Confidence: ${pose.overallConfidence}, dimensions: ${pose.frameWidth}x${pose.frameHeight}")
                                        }
                                        onPoseDetected(pose)
                                    }
                                )
                            }

                        Log.d("FormCheckAI_Camera", "Attempting to unbind use cases and bindToLifecycle...")
                        cameraProvider.unbindAll()
                        cameraProvider.bindToLifecycle(
                            lifecycleOwner,
                            cameraSelector,
                            preview,
                            imageAnalysis
                        )
                        Log.d("FormCheckAI_Camera", "Successfully bound CameraX lifecycle to preview and image analysis.")
                        initializationError = null
                    } catch (e: Exception) {
                        Log.e("FormCheckAI_Camera", "Failed to bind camera use cases inside listener", e)
                        initializationError = e.localizedMessage ?: "Unknown Camera Error"
                    }
                }, ContextCompat.getMainExecutor(context))
            }
        } else {
            ErrorOverlay(
                message = initializationError ?: "",
                onRetry = {
                    Log.d("FormCheckAI_Camera", "User clicked retry button in failure overlay.")
                    initializationError = null
                    retryCount++
                }
            )
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            Log.d("FormCheckAI_Camera", "CameraPreview composable onDispose - shutting down camera executor.")
            cameraExecutor.shutdown()
        }
    }
}

@Composable
fun ErrorOverlay(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBg.copy(alpha = 0.94f)),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .padding(24.dp)
                .fillMaxWidth(0.9f),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .background(DeepRuby, shape = CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.VideocamOff,
                    contentDescription = "Camera Off Indicator",
                    tint = NeonRuby,
                    modifier = Modifier.size(32.dp)
                )
            }
            
            Spacer(modifier = Modifier.height(20.dp))
            
            Text(
                text = stringResource(R.string.camera_init_failed_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = TextWhite,
                textAlign = TextAlign.Center
            )
            
            Spacer(modifier = Modifier.height(10.dp))
            
            Text(
                text = stringResource(R.string.camera_init_failed_desc),
                style = MaterialTheme.typography.bodyMedium,
                color = TextGray,
                textAlign = TextAlign.Center,
                lineHeight = 20.sp
            )
            
            if (message.isNotEmpty() && message != stringResource(R.string.camera_init_failed_desc)) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "Reason: $message",
                    style = MaterialTheme.typography.labelSmall,
                    color = NeonRuby,
                    textAlign = TextAlign.Center,
                    lineHeight = 14.sp
                )
            }
            
            Spacer(modifier = Modifier.height(28.dp))
            
            Button(
                onClick = onRetry,
                colors = ButtonDefaults.buttonColors(
                    containerColor = ElectricLime,
                    contentColor = ObsidianBg
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth(0.8f)
                    .height(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = "Retry Action",
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.camera_retry_button),
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
            }
        }
    }
}
