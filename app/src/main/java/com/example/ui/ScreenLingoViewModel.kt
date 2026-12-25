package com.example.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.TranslationEngine
import com.example.ai.TranslationOutcome
import com.example.data.local.AppDatabase
import com.example.data.local.PreferencesRepository
import com.example.data.local.TranslationRecord
import com.example.data.local.TranslationRepository
import com.example.model.AppSettings
import com.example.model.BubbleColorPreset
import com.example.model.DetectedTextBlock
import com.example.model.ThemeMode
import com.example.model.TranslationDirection
import com.example.model.TranslationStyle
import com.example.model.TranslationUiState
import com.example.ocr.ScreenOcrEngine
import com.example.service.OverlayServiceState
import com.example.service.OverlayStateHolder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val TAG = "ScreenLingoVM"

data class StudioState(
    val inputText: String = "",
    val direction: TranslationDirection = TranslationDirection.AUTO,
    val style: TranslationStyle = TranslationStyle.CONVERSATIONAL,
    val isReplyMode: Boolean = false,
    val translationState: TranslationUiState = TranslationUiState.Idle,
    val lastSavedId: Long = -1L,
    val isFavorite: Boolean = false,
    val pickedBlocks: List<DetectedTextBlock> = emptyList(),
    val selectedBlockIds: Set<Int> = emptySet(),
    val isScanningImage: Boolean = false,
    val imageScanError: String? = null
)

class ScreenLingoViewModel(application: Application) : AndroidViewModel(application) {

    private val preferencesRepo = PreferencesRepository(application.applicationContext)
    private val translationRepo = TranslationRepository(
        AppDatabase.getInstance(application.applicationContext).translationDao()
    )
    private val translationEngine = TranslationEngine()
    private val ocrEngine = ScreenOcrEngine()

    val settings: StateFlow<AppSettings> = preferencesRepo.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppSettings())

    val overlayState: StateFlow<OverlayServiceState> = OverlayStateHolder.state

    val allHistory: StateFlow<List<TranslationRecord>> = translationRepo.allTranslations
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val favoriteHistory: StateFlow<List<TranslationRecord>> = translationRepo.favoriteTranslations
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    val filteredHistory: StateFlow<List<TranslationRecord>> = combine(allHistory, _searchQuery) { list, q ->
        val trimmed = q.trim()
        if (trimmed.isEmpty()) list
        else list.filter {
            it.sourceText.contains(trimmed, ignoreCase = true) ||
                it.translatedText.contains(trimmed, ignoreCase = true) ||
                it.mode.contains(trimmed, ignoreCase = true)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val filteredFavorites: StateFlow<List<TranslationRecord>> = combine(favoriteHistory, _searchQuery) { list, q ->
        val trimmed = q.trim()
        if (trimmed.isEmpty()) list
        else list.filter {
            it.sourceText.contains(trimmed, ignoreCase = true) ||
                it.translatedText.contains(trimmed, ignoreCase = true)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _studioState = MutableStateFlow(StudioState())
    val studioState: StateFlow<StudioState> = _studioState.asStateFlow()

    init {
        viewModelScope.launch {
            settings.collect { current ->
                if (_studioState.value.inputText.isEmpty() && _studioState.value.translationState is TranslationUiState.Idle) {
                    _studioState.value = _studioState.value.copy(
                        direction = current.defaultDirection,
                        style = current.translationStyle
                    )
                }
            }
        }
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun updateStudioInput(text: String) {
        _studioState.value = _studioState.value.copy(inputText = text)
    }

    fun setStudioDirection(direction: TranslationDirection, replyMode: Boolean = false) {
        _studioState.value = _studioState.value.copy(
            direction = direction,
            isReplyMode = replyMode
        )
    }

    fun setStudioStyle(style: TranslationStyle) {
        _studioState.value = _studioState.value.copy(style = style)
    }

    fun swapStudioDirection() {
        val current = _studioState.value
        val nextDir = when (current.direction) {
            TranslationDirection.EN_TO_HI -> TranslationDirection.HI_TO_EN
            TranslationDirection.HI_TO_EN -> TranslationDirection.EN_TO_HI
            TranslationDirection.AUTO -> TranslationDirection.HI_TO_EN
        }
        val nextInput = (current.translationState as? TranslationUiState.Success)
            ?.result?.combinedTranslation ?: current.inputText
        _studioState.value = current.copy(
            direction = nextDir,
            isReplyMode = false,
            inputText = nextInput,
            translationState = TranslationUiState.Idle
        )
    }

    fun clearStudio() {
        _studioState.value = _studioState.value.copy(
            inputText = "",
            translationState = TranslationUiState.Idle,
            lastSavedId = -1L,
            isFavorite = false,
            pickedBlocks = emptyList(),
            selectedBlockIds = emptySet(),
            imageScanError = null
        )
    }

    fun translateStudioText(overrideText: String? = null) {
        val state = _studioState.value
        val textToTranslate = (overrideText ?: state.inputText).trim()
        if (textToTranslate.isEmpty()) {
            _studioState.value = state.copy(
                translationState = TranslationUiState.Error("Enter text, paste a message, or pick a screenshot.")
            )
            return
        }
        _studioState.value = state.copy(
            inputText = textToTranslate,
            translationState = TranslationUiState.Loading,
            isFavorite = false
        )

        viewModelScope.launch {
            val outcome = translationEngine.translateText(
                text = textToTranslate,
                direction = state.direction,
                style = state.style,
                isReplyMode = state.isReplyMode
            )
            handleTranslationOutcome(
                outcome = outcome,
                modeLabel = if (state.isReplyMode) "Chat Reply" else state.direction.shortLabel
            )
        }
    }

    fun scanPickedImage(uri: Uri) {
        _studioState.value = _studioState.value.copy(
            isScanningImage = true,
            imageScanError = null,
            pickedBlocks = emptyList(),
            selectedBlockIds = emptySet(),
            translationState = TranslationUiState.Idle
        )
        viewModelScope.launch {
            val bitmap = loadScaledBitmap(uri)
            if (bitmap == null) {
                _studioState.value = _studioState.value.copy(
                    isScanningImage = false,
                    imageScanError = "Couldn't read that image. Please try another screenshot."
                )
                return@launch
            }
            val blocks = try {
                ocrEngine.recognizeTextBlocks(bitmap)
            } finally {
                if (!bitmap.isRecycled) bitmap.recycle()
            }
            if (blocks.isEmpty()) {
                _studioState.value = _studioState.value.copy(
                    isScanningImage = false,
                    imageScanError = "No readable text detected in this image."
                )
                return@launch
            }
            _studioState.value = _studioState.value.copy(
                isScanningImage = false,
                pickedBlocks = blocks,
                selectedBlockIds = blocks.map { it.id }.toSet(),
                inputText = blocks.joinToString("\n") { it.text }
            )
        }
    }

    fun togglePickedBlock(blockId: Int) {
        val current = _studioState.value
        val nextIds = if (blockId in current.selectedBlockIds) {
            current.selectedBlockIds - blockId
        } else {
            current.selectedBlockIds + blockId
        }
        val combined = current.pickedBlocks.filter { it.id in nextIds }.joinToString("\n") { it.text }
        _studioState.value = current.copy(selectedBlockIds = nextIds, inputText = combined)
    }

    fun selectAllPickedBlocks() {
        val current = _studioState.value
        val allIds = current.pickedBlocks.map { it.id }.toSet()
        _studioState.value = current.copy(
            selectedBlockIds = allIds,
            inputText = current.pickedBlocks.joinToString("\n") { it.text }
        )
    }

    fun translateSelectedBlocks() {
        val state = _studioState.value
        val selected = state.pickedBlocks.filter { it.id in state.selectedBlockIds }
        if (selected.isEmpty()) {
            translateStudioText()
            return
        }
        _studioState.value = state.copy(translationState = TranslationUiState.Loading, isFavorite = false)
        viewModelScope.launch {
            val outcome = translationEngine.translateBlocks(
                blocks = selected,
                direction = state.direction,
                style = state.style,
                isReplyMode = false
            )
            handleTranslationOutcome(outcome = outcome, modeLabel = "Image OCR")
        }
    }

    private suspend fun handleTranslationOutcome(outcome: TranslationOutcome, modeLabel: String) {
        when (outcome) {
            is TranslationOutcome.Success -> {
                var savedId = -1L
                if (settings.value.saveHistoryEnabled) {
                    savedId = translationRepo.save(
                        sourceText = outcome.result.combinedOriginal,
                        translatedText = outcome.result.combinedTranslation,
                        sourceLang = outcome.result.detectedSourceLanguage,
                        targetLang = outcome.result.targetLanguage,
                        mode = modeLabel
                    )
                }
                _studioState.value = _studioState.value.copy(
                    translationState = TranslationUiState.Success(outcome.result),
                    lastSavedId = savedId,
                    isFavorite = false
                )
            }

            is TranslationOutcome.Error -> {
                _studioState.value = _studioState.value.copy(
                    translationState = TranslationUiState.Error(outcome.message)
                )
            }
        }
    }

    fun toggleStudioFavorite() {
        val state = _studioState.value
        val success = (state.translationState as? TranslationUiState.Success)?.result ?: return
        viewModelScope.launch {
            if (state.lastSavedId > 0L) {
                val next = !state.isFavorite
                translationRepo.setFavoriteById(state.lastSavedId, next)
                _studioState.value = _studioState.value.copy(isFavorite = next)
            } else {
                val id = translationRepo.save(
                    sourceText = success.combinedOriginal,
                    translatedText = success.combinedTranslation,
                    sourceLang = success.detectedSourceLanguage,
                    targetLang = success.targetLanguage,
                    mode = if (state.isReplyMode) "Chat Reply" else state.direction.shortLabel
                )
                if (id > 0L) {
                    translationRepo.setFavoriteById(id, true)
                    _studioState.value = _studioState.value.copy(lastSavedId = id, isFavorite = true)
                }
            }
        }
    }

    fun toggleRecordFavorite(record: TranslationRecord) {
        viewModelScope.launch { translationRepo.toggleFavorite(record) }
    }

    fun deleteRecord(record: TranslationRecord) {
        viewModelScope.launch { translationRepo.deleteById(record.id) }
    }

    fun clearAllHistory() {
        viewModelScope.launch { translationRepo.clearAll() }
    }

    fun clearNonFavoriteHistory() {
        viewModelScope.launch { translationRepo.clearNonFavorites() }
    }

    // Settings updates
    fun setThemeMode(mode: ThemeMode) = viewModelScope.launch { preferencesRepo.setThemeMode(mode) }
    fun setDefaultDirection(dir: TranslationDirection) = viewModelScope.launch { preferencesRepo.setDefaultDirection(dir) }
    fun setTranslationStyle(style: TranslationStyle) = viewModelScope.launch { preferencesRepo.setTranslationStyle(style) }
    fun setBubbleSizeDp(sizeDp: Int) = viewModelScope.launch { preferencesRepo.setBubbleSizeDp(sizeDp) }
    fun setBubbleOpacity(opacity: Float) = viewModelScope.launch { preferencesRepo.setBubbleOpacity(opacity) }
    fun setBubbleColorPreset(preset: BubbleColorPreset) = viewModelScope.launch { preferencesRepo.setBubbleColorPreset(preset) }
    fun setAutoSnapToEdge(enabled: Boolean) = viewModelScope.launch { preferencesRepo.setAutoSnapToEdge(enabled) }
    fun setReelsAutoCapture(enabled: Boolean) = viewModelScope.launch { preferencesRepo.setReelsAutoCapture(enabled) }
    fun setReelsIntervalSec(sec: Int) = viewModelScope.launch { preferencesRepo.setReelsIntervalSec(sec) }
    fun setFullScreenDefault(enabled: Boolean) = viewModelScope.launch { preferencesRepo.setFullScreenDefault(enabled) }
    fun setSaveHistoryEnabled(enabled: Boolean) = viewModelScope.launch { preferencesRepo.setSaveHistoryEnabled(enabled) }

    private suspend fun loadScaledBitmap(uri: Uri): Bitmap? = withContext(Dispatchers.IO) {
        try {
            val resolver = getApplication<Application>().contentResolver
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, boundsOpts) }
            val maxDim = 1600
            var sampleSize = 1
            while (boundsOpts.outWidth / sampleSize > maxDim || boundsOpts.outHeight / sampleSize > maxDim) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, decodeOpts) }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to load picked image", e)
            null
        }
    }

    override fun onCleared() {
        ocrEngine.close()
        super.onCleared()
    }
}
