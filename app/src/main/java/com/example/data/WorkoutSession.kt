package com.example.data

import android.os.Parcelable
import androidx.annotation.Keep

@Keep
data class WorkoutSession(
    val id: String,
    val timestamp: Long,
    val exerciseName: String = "Squat",
    val score: Int,
    val tips: List<String>,
    val statusColor: String, // "GREEN", "YELLOW", "RED"
    val maxDepthPercent: Int = 0,
    val minTorsoAngleDegrees: Float = 0f
) {
    val statusLabel: String
        get() = when (statusColor.uppercase()) {
            "GREEN" -> "Good Form"
            "YELLOW" -> "Moderate Form"
            else -> "Needs Work"
        }
}
