package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.analysis.FormCheckAnalyzer
import com.example.analysis.FrameAnalysisResult
import com.example.analysis.WorkoutSessionResult
import com.example.data.SessionStorage
import com.example.data.WorkoutSession
import com.example.pose.DetectedPose
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.UUID

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val storage = SessionStorage(application)
    private val formAnalyzer = FormCheckAnalyzer()

    // Preferences / Local Storage states
    private val _lastSession = MutableStateFlow<WorkoutSession?>(null)
    val lastSession: StateFlow<WorkoutSession?> = _lastSession.asStateFlow()

    private val _sessionHistory = MutableStateFlow<List<WorkoutSession>>(emptyList())
    val sessionHistory: StateFlow<List<WorkoutSession>> = _sessionHistory.asStateFlow()

    // Real-time camera analytic feed states
    private val _currentPose = MutableStateFlow<DetectedPose?>(null)
    val currentPose: StateFlow<DetectedPose?> = _currentPose.asStateFlow()

    private val _realtimeAnalysis = MutableStateFlow<FrameAnalysisResult?>(null)
    val realtimeAnalysis: StateFlow<FrameAnalysisResult?> = _realtimeAnalysis.asStateFlow()

    // Active session results (transient, shown on ResultsScreen)
    private val _activeSessionResult = MutableStateFlow<WorkoutSessionResult?>(null)
    val activeSessionResult: StateFlow<WorkoutSessionResult?> = _activeSessionResult.asStateFlow()

    // Camera settings
    private val _isFrontCamera = MutableStateFlow(true)
    val isFrontCamera: StateFlow<Boolean> = _isFrontCamera.asStateFlow()

    init {
        loadDataFromStorage()
    }

    fun loadDataFromStorage() {
        viewModelScope.launch {
            _lastSession.value = storage.getLastSession()
            _sessionHistory.value = storage.getHistory()
        }
    }

    fun toggleCamera() {
        _isFrontCamera.value = !_isFrontCamera.value
    }

    fun startFormCheck() {
        _currentPose.value = null
        _realtimeAnalysis.value = null
        _activeSessionResult.value = null
        formAnalyzer.reset()
    }

    fun onFramePoseDetected(pose: DetectedPose?) {
        _currentPose.value = pose
        val result = formAnalyzer.analyzeFrame(pose)
        _realtimeAnalysis.value = result
    }

    fun finishFormCheckSession() {
        viewModelScope.launch {
            val result = formAnalyzer.completeSession()
            _activeSessionResult.value = result

            // Construct new session
            val newSession = WorkoutSession(
                id = UUID.randomUUID().toString(),
                timestamp = System.currentTimeMillis(),
                exerciseName = "Squat",
                score = result.score,
                tips = result.tips,
                statusColor = result.statusColor,
                maxDepthPercent = result.maxDepthPercent,
                minTorsoAngleDegrees = result.minTorsoAngleDegrees
            )

            // Save to database/prefs
            storage.saveLastSession(newSession)

            // Reload States
            _lastSession.value = newSession
            _sessionHistory.value = storage.getHistory()
        }
    }

    fun clearAllData() {
        viewModelScope.launch {
            storage.clearAll()
            _lastSession.value = null
            _sessionHistory.value = emptyList()
        }
    }
}
