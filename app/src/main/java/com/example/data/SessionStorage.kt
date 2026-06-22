package com.example.data

import android.content.Context
import android.content.SharedPreferences

class SessionStorage(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("formcheck_prefs", Context.MODE_PRIVATE)

    fun saveLastSession(session: WorkoutSession) {
        val serialized = serializeSession(session)
        prefs.edit()
            .putString(KEY_LAST_SESSION, serialized)
            .apply()

        // Also add to history list
        val currentHistory = getHistory().toMutableList()
        currentHistory.add(0, session) // Add to top of list
        // Limit history to last 50 items to keep simple storage performant
        val limitedHistory = currentHistory.take(50)
        saveHistoryList(limitedHistory)
    }

    fun getLastSession(): WorkoutSession? {
        val serialized = prefs.getString(KEY_LAST_SESSION, null) ?: return null
        return deserializeSession(serialized)
    }

    fun getHistory(): List<WorkoutSession> {
        val historySet = prefs.getString(KEY_HISTORY, null) ?: return emptyList()
        if (historySet.isEmpty()) return emptyList()
        return historySet.split(";;")
            .mapNotNull { deserializeSession(it) }
    }

    private fun saveHistoryList(history: List<WorkoutSession>) {
        val serialized = history.joinToString(";;") { serializeSession(it) }
        prefs.edit()
            .putString(KEY_HISTORY, serialized)
            .apply()
    }

    fun clearAll() {
        prefs.edit().clear().apply()
    }

    private fun serializeSession(session: WorkoutSession): String {
        val tipsCsv = session.tips.joinToString(",") { it.replace(",", "&&") }
        return listOf(
            session.id,
            session.timestamp.toString(),
            session.exerciseName,
            session.score.toString(),
            tipsCsv,
            session.statusColor,
            session.maxDepthPercent.toString(),
            session.minTorsoAngleDegrees.toString()
        ).joinToString("|")
    }

    private fun deserializeSession(str: String): WorkoutSession? {
        return try {
            val parts = str.split("|")
            if (parts.size < 6) return null
            val id = parts[0]
            val timestamp = parts[1].toLong()
            val exerciseName = parts[2]
            val score = parts[3].toInt()
            val tipsCsv = parts[4]
            val tips = if (tipsCsv.isEmpty()) emptyList() else tipsCsv.split(",").map { it.replace("&&", ",") }
            val statusColor = parts[5]
            val maxDepthPercent = if (parts.size > 6) parts[6].toInt() else 0
            val minTorsoAngle = if (parts.size > 7) parts[7].toFloat() else 0f

            WorkoutSession(
                id = id,
                timestamp = timestamp,
                exerciseName = exerciseName,
                score = score,
                tips = tips,
                statusColor = statusColor,
                maxDepthPercent = maxDepthPercent,
                minTorsoAngleDegrees = minTorsoAngle
            )
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    companion object {
        private const val KEY_LAST_SESSION = "last_session"
        private const val KEY_HISTORY = "history"
    }
}
