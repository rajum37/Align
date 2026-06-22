package com.example.analysis

import android.graphics.PointF
import com.example.pose.DetectedPose
import com.example.pose.PosePoint
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.sqrt

data class FrameAnalysisResult(
    val hasPerson: Boolean,
    val hasGoodLighting: Boolean,
    val liveFeedback: String,
    val kneeAngle: Float,
    val torsoAngle: Float,
    val hipKneeDepthDiff: Float,
    val squatState: SquatState,
    val repCount: Int,
    val scoreHint: Int
)

enum class SquatState {
    STANDING,
    DESCENDING,
    BOTTOM_OF_SQUAT,
    ASCENDING,
    UNKNOWN
}

class FormCheckAnalyzer {

    // Running metrics to aggregate the overall session score
    private var minKneeAngleAchieved = 180f
    private var maxTorsoAngleDuringSquat = 0f
    private var highestRepConfidence = 0f
    private var squatRepCount = 0
    private var currentState = SquatState.STANDING

    // Keep feedback smooth by averaging or applying a simple low-pass filter / latching
    private var frameCountSinceLastStateChange = 0
    private var lastFeedback = "Ready. Start lowering your hips to begin."

    fun reset() {
        minKneeAngleAchieved = 180f
        maxTorsoAngleDuringSquat = 0f
        highestRepConfidence = 0f
        squatRepCount = 0
        currentState = SquatState.STANDING
        frameCountSinceLastStateChange = 0
        lastFeedback = "Ready. Start lowering your hips to begin."
    }

    fun analyzeFrame(pose: DetectedPose?): FrameAnalysisResult {
        if (pose == null || !pose.isPersonDetected()) {
            return FrameAnalysisResult(
                hasPerson = false,
                hasGoodLighting = true,
                liveFeedback = "Step back so your full body is visible",
                kneeAngle = 180f,
                torsoAngle = 0f,
                hipKneeDepthDiff = 0f,
                squatState = SquatState.UNKNOWN,
                repCount = squatRepCount,
                scoreHint = 0
            )
        }

        // Check overall lighting / tracking confidence
        if (pose.overallConfidence < 0.45f) {
            return FrameAnalysisResult(
                hasPerson = true,
                hasGoodLighting = false,
                liveFeedback = "Improve lighting and keep your body in frame",
                kneeAngle = 180f,
                torsoAngle = 0f,
                hipKneeDepthDiff = 0f,
                squatState = SquatState.UNKNOWN,
                repCount = squatRepCount,
                scoreHint = 0
            )
        }

        // Determine which side of the body is visible with higher confidence
        val leftSideConf = (pose.leftShoulder?.confidence ?: 0f) + (pose.leftHip?.confidence ?: 0f) + 
                           (pose.leftKnee?.confidence ?: 0f) + (pose.leftAnkle?.confidence ?: 0f)
        val rightSideConf = (pose.rightShoulder?.confidence ?: 0f) + (pose.rightHip?.confidence ?: 0f) + 
                            (pose.rightKnee?.confidence ?: 0f) + (pose.rightAnkle?.confidence ?: 0f)

        val useLeftSide = leftSideConf >= rightSideConf

        val shoulder = if (useLeftSide) pose.leftShoulder else pose.rightShoulder
        val hip = if (useLeftSide) pose.leftHip else pose.rightHip
        val knee = if (useLeftSide) pose.leftKnee else pose.rightKnee
        val ankle = if (useLeftSide) pose.leftAnkle else pose.rightAnkle

        if (shoulder == null || hip == null || knee == null || ankle == null) {
            return FrameAnalysisResult(
                hasPerson = true,
                hasGoodLighting = true,
                liveFeedback = "Position your body sideways to the camera",
                kneeAngle = 180f,
                torsoAngle = 0f,
                hipKneeDepthDiff = 0f,
                squatState = SquatState.UNKNOWN,
                repCount = squatRepCount,
                scoreHint = 0
            )
        }

        // Compute Knee Angle (Hip - Knee - Ankle)
        val kneeAngle = calculateAngle(hip, knee, ankle).toFloat()

        // Compute Torso Angle (Shoulder - Hip relative to gravity vertical axis [0f, -1f])
        val torsoAngle = calculateTorsoAngle(shoulder, hip).toFloat()

        // Hip-Knee depth diff: hip.y - knee.y
        // Bigger y is lower in screen coord, so when hip drops below knee, hip.y > knee.y
        val hipKneeDepthDiff = hip.y - knee.y

        // Track minimum knee angle (maximum depth) and maximum torso angle
        if (kneeAngle < 150f) {
            if (kneeAngle < minKneeAngleAchieved) {
                minKneeAngleAchieved = kneeAngle
            }
            if (torsoAngle > maxTorsoAngleDuringSquat) {
                maxTorsoAngleDuringSquat = torsoAngle
            }
        }

        val overallConf = (shoulder.confidence + hip.confidence + knee.confidence + ankle.confidence) / 4f
        if (overallConf > highestRepConfidence) {
            highestRepConfidence = overallConf
        }

        // State Machine for Rep Tracking
        // Standing: knee > 160 deg
        // Descending: knee decreasing from 160 -> 110 deg
        // Bottom: knee < 110 deg
        // Ascending: knee increasing from 110 -> 160 deg
        val previousState = currentState
        when (currentState) {
            SquatState.STANDING -> {
                if (kneeAngle < 155f) {
                    currentState = SquatState.DESCENDING
                }
            }
            SquatState.DESCENDING -> {
                if (kneeAngle <= 110f) {
                    currentState = SquatState.BOTTOM_OF_SQUAT
                } else if (kneeAngle > 160f) {
                    currentState = SquatState.STANDING
                }
            }
            SquatState.BOTTOM_OF_SQUAT -> {
                if (kneeAngle > 115f) {
                    currentState = SquatState.ASCENDING
                }
            }
            SquatState.ASCENDING -> {
                if (kneeAngle >= 160f) {
                    currentState = SquatState.STANDING
                    squatRepCount++ // Successfully completed 1 rep!
                } else if (kneeAngle < 110f) {
                    currentState = SquatState.BOTTOM_OF_SQUAT
                }
            }
            SquatState.UNKNOWN -> {
                if (kneeAngle >= 160f) {
                    currentState = SquatState.STANDING
                } else {
                    currentState = SquatState.DESCENDING
                }
            }
        }

        // Live feedback string engine
        var feedback = "Ready. Start lowering your hips."
        if (currentState == SquatState.DESCENDING) {
            feedback = if (kneeAngle > 130f) {
                "Drop your hips lower..."
            } else {
                "Almost there! Keep descending."
            }
        } else if (currentState == SquatState.BOTTOM_OF_SQUAT) {
            feedback = "Great depth! Power up through your heels."
        } else if (currentState == SquatState.ASCENDING) {
            feedback = "Pushing up! Keep chest proud."
        } else if (currentState == SquatState.STANDING && squatRepCount > 0) {
            feedback = "Rep $squatRepCount complete! Stay steady."
        }

        // Overlay torso angle warning if chest leans too model forward
        if (torsoAngle > 38f && currentState != SquatState.STANDING) {
            feedback = "Keep your chest upright!"
        }

        // Score Hint
        val scoreHint = calculateInstantScore(minKneeAngleAchieved, maxTorsoAngleDuringSquat)

        return FrameAnalysisResult(
            hasPerson = true,
            hasGoodLighting = true,
            liveFeedback = feedback,
            kneeAngle = kneeAngle,
            torsoAngle = torsoAngle,
            hipKneeDepthDiff = hipKneeDepthDiff,
            squatState = currentState,
            repCount = squatRepCount,
            scoreHint = scoreHint
        )
    }

    private fun calculateInstantScore(minKnee: Float, maxTorso: Float): Int {
        if (minKnee > 150f) return 100 // Standing state, no discount yet
        var score = 100

        // Knee flexion depth checks
        if (minKnee > 120f) {
            score -= 30 // Extremely shallow
        } else if (minKnee > 105f) {
            score -= 15 // Slightly shallow
        } else if (minKnee < 75f) {
            score -= 5  // Too deep (hyperextension or knee stress), slight discount
        }

        // Torso angle checks
        if (maxTorso > 45f) {
            score -= 25 // Severe forward lean
        } else if (maxTorso > 35f) {
            score -= 10 // Mild forward lean
        }

        return score.coerceIn(20, 100)
    }

    fun completeSession(): WorkoutSessionResult {
        val finalScore = calculateInstantScore(minKneeAngleAchieved, maxTorsoAngleDuringSquat)
        val tips = mutableListOf<String>()

        val squatCompleteness: String
        val statusColor: String

        if (minKneeAngleAchieved > 130f) {
            tips.add("Increase squat depth. Try to lower your search line until thighs are near-parallel with the floor.")
            tips.add("Place weight evenly in your heels, pushing knees outward as you drop.")
            squatCompleteness = "Incomplete Depth"
            statusColor = "RED"
        } else {
            if (minKneeAngleAchieved > 105f) {
                tips.add("Try squatting slightly lower (thighs exactly parallel to floor) for maximum leg engagement.")
            } else {
                tips.add("Excellent depth! You achieved a solid parallel squat which recruits major glutes and quads.")
            }

            if (maxTorsoAngleDuringSquat > 35f) {
                tips.add("Keep your chest upright. Engage your core and gaze straight ahead to avoid excessive forward lean.")
            } else {
                tips.add("Good upright posture! Your spinal alignment is extremely strong.")
            }
            statusColor = if (finalScore >= 80) "GREEN" else "YELLOW"
        }

        if (squatRepCount == 0) {
            tips.add("Perform at least 1 squat rep slowly inside the camera frame to assess form details.")
        }

        // Compute hip depth percent
        // min knee angle achievement mapped (180deg = 0%, 90deg = 100%)
        val depthPercent = (((180f - minKneeAngleAchieved) / 90f) * 100f).toInt().coerceIn(0, 110)

        return WorkoutSessionResult(
            score = finalScore,
            statusColor = statusColor,
            tips = tips,
            maxDepthPercent = depthPercent,
            minTorsoAngleDegrees = maxTorsoAngleDuringSquat,
            repsCompleted = squatRepCount
        )
    }

    private fun calculateAngle(a: PosePoint, b: PosePoint, c: PosePoint): Double {
        val rawAngle = Math.toDegrees(
            atan2((c.y - b.y).toDouble(), (c.x - b.x).toDouble()) -
            atan2((a.y - b.y).toDouble(), (a.x - b.x).toDouble())
        )
        var angle = abs(rawAngle)
        if (angle > 180.0) {
            angle = 360.0 - angle
        }
        return angle
    }

    private fun calculateTorsoAngle(shoulder: PosePoint, hip: PosePoint): Double {
        // Compute angle of shoulder-to-hip line relative to the vertical downward axis [0f, 1f]
        // Frame screen coordinates: top-left is 0,0. Hips are below shoulders (larger y).
        val dx = (hip.x - shoulder.x).toDouble()
        val dy = (hip.y - shoulder.y).toDouble()
        
        val angleInRad = atan2(dx, dy)
        return abs(Math.toDegrees(angleInRad))
    }
}

data class WorkoutSessionResult(
    val score: Int,
    val statusColor: String,
    val tips: List<String>,
    val maxDepthPercent: Int,
    val minTorsoAngleDegrees: Float,
    val repsCompleted: Int
)
