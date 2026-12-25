package com.example.service

import com.example.model.DetectedTextBlock
import com.example.model.ScreenTranslationResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class OverlayServiceState(
    val isRunning: Boolean = false,
    val isBubbleHidden: Boolean = false,
    val isBubbleMinimized: Boolean = false,
    val isCaptureReady: Boolean = false,
    val isScanning: Boolean = false,
    val isReelsAutoActive: Boolean = false,
    val isFullScreenMode: Boolean = false,
    val lastDetectedBlocks: List<DetectedTextBlock> = emptyList(),
    val lastResult: ScreenTranslationResult? = null,
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

object OverlayStateHolder {
    private val _state = MutableStateFlow(OverlayServiceState())
    val state: StateFlow<OverlayServiceState> = _state.asStateFlow()

    fun update(transform: (OverlayServiceState) -> OverlayServiceState) {
        _state.update(transform)
    }

    fun reset() {
        _state.value = OverlayServiceState()
    }
}
