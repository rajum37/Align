package com.example.pose

data class PosePoint(
    val x: Float,          // Coordinates mapped relative to frame size or normalized [0..1]
    val y: Float,
    val confidence: Float
)

data class DetectedPose(
    val leftShoulder: PosePoint?,
    val rightShoulder: PosePoint?,
    val leftHip: PosePoint?,
    val rightHip: PosePoint?,
    val leftKnee: PosePoint?,
    val rightKnee: PosePoint?,
    val leftAnkle: PosePoint?,
    val rightAnkle: PosePoint?,
    val leftEar: PosePoint? = null,
    val rightEar: PosePoint? = null,
    val overallConfidence: Float,
    val frameWidth: Int,
    val frameHeight: Int
) {
    fun isPersonDetected(): Boolean {
        // Person is detected if we see at least hips and knees and shoulders with a reasonable threshold
        val requiredPoints = listOf(leftHip, rightHip, leftKnee, rightKnee)
        val validPointsCount = requiredPoints.count { it != null && it.confidence > 0.4f }
        return validPointsCount >= 2
    }
}
