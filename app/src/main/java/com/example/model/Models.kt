package com.example.model

enum class ThemeMode(val label: String) {
    DARK("Dark"),
    LIGHT("Light"),
    SYSTEM("System")
}

enum class TranslationDirection(val label: String, val shortLabel: String) {
    AUTO("Auto Detect", "AUTO"),
    EN_TO_HI("English → Hindi", "EN → HI"),
    HI_TO_EN("Hindi → English", "HI → EN")
}

enum class TranslationStyle(val label: String, val description: String) {
    CONVERSATIONAL("Conversational", "Natural everyday tone"),
    HINGLISH("Hinglish", "Casual Roman Hindi mix"),
    FORMAL("Polite / Formal", "Clean professional tone")
}

enum class BubbleColorPreset(
    val label: String,
    val startHex: Long,
    val endHex: Long
) {
    CYAN_INDIGO("Cyan Wave", 0xFF22D3EE, 0xFF6366F1),
    EMERALD_TEAL("Emerald", 0xFF34D399, 0xFF0EA5E9),
    AMBER_ROSE("Sunset", 0xFFFB923C, 0xFFE11D48),
    OBSIDIAN("Stealth", 0xFF334155, 0xFF0F172A)
}

data class NormalizedBounds(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
)

data class DetectedTextBlock(
    val id: Int,
    val text: String,
    val bounds: NormalizedBounds,
    val isDevanagari: Boolean
)

data class TranslatedBlock(
    val id: Int,
    val original: String,
    val translated: String,
    val bounds: NormalizedBounds? = null
)

data class ScreenTranslationResult(
    val detectedSourceLanguage: String,
    val targetLanguage: String,
    val combinedOriginal: String,
    val combinedTranslation: String,
    val blocks: List<TranslatedBlock>,
    val note: String? = null
)

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val defaultDirection: TranslationDirection = TranslationDirection.AUTO,
    val translationStyle: TranslationStyle = TranslationStyle.CONVERSATIONAL,
    val bubbleSizeDp: Int = 56,
    val bubbleOpacity: Float = 0.94f,
    val bubbleColorPreset: BubbleColorPreset = BubbleColorPreset.CYAN_INDIGO,
    val autoSnapToEdge: Boolean = true,
    val reelsAutoCaptureEnabled: Boolean = false,
    val reelsCaptureIntervalSec: Int = 3,
    val fullScreenOverlayDefault: Boolean = false,
    val saveHistoryEnabled: Boolean = true
)

sealed interface TranslationUiState {
    data object Idle : TranslationUiState
    data object Loading : TranslationUiState
    data class Success(val result: ScreenTranslationResult) : TranslationUiState
    data class Error(val message: String) : TranslationUiState
}
