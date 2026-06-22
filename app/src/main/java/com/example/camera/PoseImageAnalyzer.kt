package com.example.camera

import android.annotation.SuppressLint
import android.util.Log
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.example.pose.DetectedPose
import com.example.pose.PosePoint
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.pose.Pose
import com.google.mlkit.vision.pose.PoseDetection
import com.google.mlkit.vision.pose.PoseDetector
import com.google.mlkit.vision.pose.PoseLandmark
import com.google.mlkit.vision.pose.defaults.PoseDetectorOptions

class PoseImageAnalyzer(
    private val onPoseDetected: (DetectedPose?) -> Unit
) : ImageAnalysis.Analyzer {

    private val options = PoseDetectorOptions.Builder()
        .setDetectorMode(PoseDetectorOptions.STREAM_MODE)
        .build()

    private val poseDetector: PoseDetector = PoseDetection.getClient(options)
    private var lastLoggedTime = 0L

    init {
        Log.d("FormCheckAI_Analyzer", "PoseImageAnalyzer initialized. PoseDetector client fetched.")
    }

    @SuppressLint("UnsafeOptInUsageError")
    override fun analyze(imageProxy: ImageProxy) {
        val currentTime = System.currentTimeMillis()
        val shouldLogFrame = currentTime - lastLoggedTime > 3000 // Log every 3 seconds to avoid spamming the logcat but still show liveness

        if (shouldLogFrame) {
            Log.d("FormCheckAI_Analyzer", "analyze() called with imageProxy. Format: ${imageProxy.format}, Dimension: ${imageProxy.width}x${imageProxy.height}")
        }

        val mediaImage = imageProxy.image
        if (mediaImage == null) {
            if (shouldLogFrame) {
                Log.w("FormCheckAI_Analyzer", "No media image available on current imageProxy!")
            }
            imageProxy.close()
            return
        }

        // Handle image rotations
        val rotationDegrees = imageProxy.imageInfo.rotationDegrees
        val inputImage = InputImage.fromMediaImage(mediaImage, rotationDegrees)

        // Width and height of source frame
        // Account for rotation swaps
        val isSwapped = rotationDegrees == 90 || rotationDegrees == 270
        val frameWidth = if (isSwapped) mediaImage.height else mediaImage.width
        val frameHeight = if (isSwapped) mediaImage.width else mediaImage.height

        if (shouldLogFrame) {
            Log.d("FormCheckAI_Analyzer", "InputImage prepared. Rotation: $rotationDegrees degrees, Effective Dimens: ${frameWidth}x${frameHeight}")
            lastLoggedTime = currentTime
        }

        poseDetector.process(inputImage)
            .addOnSuccessListener { pose ->
                val detected = mapMlKitPoseToLocal(pose, frameWidth, frameHeight)
                if (detected != null && detected.isPersonDetected()) {
                    if (shouldLogFrame) {
                        Log.d("FormCheckAI_Analyzer", "Pose detection success: Person detected in frame! Conf: ${detected.overallConfidence}")
                    }
                } else if (shouldLogFrame) {
                    Log.v("FormCheckAI_Analyzer", "Pose detection success: No/weak person detected in frame.")
                }
                onPoseDetected(detected)
            }
            .addOnFailureListener { e ->
                Log.e("FormCheckAI_Analyzer", "MLKit PoseDetector process failed!", e)
                onPoseDetected(null)
            }
            .addOnCompleteListener {
                imageProxy.close()
            }
    }

    private fun mapMlKitPoseToLocal(pose: Pose?, width: Int, height: Int): DetectedPose? {
        if (pose == null) return null

        val leftShoulderLM = pose.getPoseLandmark(PoseLandmark.LEFT_SHOULDER)
        val rightShoulderLM = pose.getPoseLandmark(PoseLandmark.RIGHT_SHOULDER)
        val leftHipLM = pose.getPoseLandmark(PoseLandmark.LEFT_HIP)
        val rightHipLM = pose.getPoseLandmark(PoseLandmark.RIGHT_HIP)
        val leftKneeLM = pose.getPoseLandmark(PoseLandmark.LEFT_KNEE)
        val rightKneeLM = pose.getPoseLandmark(PoseLandmark.RIGHT_KNEE)
        val leftAnkleLM = pose.getPoseLandmark(PoseLandmark.LEFT_ANKLE)
        val rightAnkleLM = pose.getPoseLandmark(PoseLandmark.RIGHT_ANKLE)
        val leftEarLM = pose.getPoseLandmark(PoseLandmark.LEFT_EAR)
        val rightEarLM = pose.getPoseLandmark(PoseLandmark.RIGHT_EAR)

        // Map MLKit PoseLandmarks to custom PosePoints.
        // We normalize the coordinates (x/width, y/height) so they map well onto screens of arbitrary size.
        fun mapLandmark(lm: PoseLandmark?): PosePoint? {
            if (lm == null) return null
            // MLKit coordinates are on the source image coordinate space.
            // Normalize them relative to width/height.
            val normX = lm.position.x / width
            val normY = lm.position.y / height
            return PosePoint(normX, normY, lm.inFrameLikelihood)
        }

        val leftShoulder = mapLandmark(leftShoulderLM)
        val rightShoulder = mapLandmark(rightShoulderLM)
        val leftHip = mapLandmark(leftHipLM)
        val rightHip = mapLandmark(rightHipLM)
        val leftKnee = mapLandmark(leftKneeLM)
        val rightKnee = mapLandmark(rightKneeLM)
        val leftAnkle = mapLandmark(leftAnkleLM)
        val rightAnkle = mapLandmark(rightAnkleLM)
        val leftEar = mapLandmark(leftEarLM)
        val rightEar = mapLandmark(rightEarLM)

        // Compute average likelihood of points
        val availPoints = listOfNotNull(leftShoulder, rightShoulder, leftHip, rightHip, leftKnee, rightKnee)
        val overallConfidence = if (availPoints.isNotEmpty()) {
            availPoints.map { it.confidence }.average().toFloat()
        } else {
            0f
        }

        return DetectedPose(
            leftShoulder = leftShoulder,
            rightShoulder = rightShoulder,
            leftHip = leftHip,
            rightHip = rightHip,
            leftKnee = leftKnee,
            rightKnee = rightKnee,
            leftAnkle = leftAnkle,
            rightAnkle = rightAnkle,
            leftEar = leftEar,
            rightEar = rightEar,
            overallConfidence = overallConfidence,
            frameWidth = width,
            frameHeight = height
        )
    }
}
