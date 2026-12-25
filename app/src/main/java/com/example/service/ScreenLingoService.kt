package com.example.service

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.util.DisplayMetrics
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.Toast
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.ai.TranslationEngine
import com.example.ai.TranslationOutcome
import com.example.data.local.AppDatabase
import com.example.data.local.PreferencesRepository
import com.example.data.local.TranslationRepository
import com.example.model.AppSettings
import com.example.model.DetectedTextBlock
import com.example.model.ScreenTranslationResult
import com.example.model.TranslationDirection
import com.example.ocr.ScreenOcrEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs

private const val TAG = "ScreenLingoService"
private const val CHANNEL_ID = "screenlingo_overlay_channel"
private const val NOTIFICATION_ID = 1042

class ScreenLingoService : Service() {

    companion object {
        const val ACTION_START_PROJECTION = "com.example.action.START_PROJECTION"
        const val ACTION_TOGGLE_VISIBILITY = "com.example.action.TOGGLE_VISIBILITY"
        const val ACTION_MINIMIZE_BUBBLE = "com.example.action.MINIMIZE_BUBBLE"
        const val ACTION_TOGGLE_REELS = "com.example.action.TOGGLE_REELS"
        const val ACTION_TRIGGER_SCAN = "com.example.action.TRIGGER_SCAN"
        const val ACTION_STOP_SERVICE = "com.example.action.STOP_SERVICE"
        const val EXTRA_RESULT_CODE = "extra_result_code"
        const val EXTRA_RESULT_DATA = "extra_result_data"
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mainHandler = Handler(Looper.getMainLooper())

    private lateinit var windowManager: WindowManager
    private lateinit var preferencesRepo: PreferencesRepository
    private lateinit var translationRepo: TranslationRepository
    private val ocrEngine = ScreenOcrEngine()
    private val translationEngine = TranslationEngine()

    private var currentSettings = AppSettings()
    private var activeDirection = TranslationDirection.AUTO

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var captureWidth = 0
    private var captureHeight = 0
    private var captureDensity = 0

    private var bubbleView: View? = null
    private var bubbleParams: WindowManager.LayoutParams? = null
    private var quickMenuView: View? = null
    private var popupView: View? = null
    private var fullScreenView: View? = null

    private var isBubbleHidden = false
    private var isBubbleMinimized = false
    private var isReelsAutoActive = false
    private var reelsJob: Job? = null
    private var scanJob: Job? = null
    private var lastSubtitleSignature: String = ""

    private var detectedBlocks: List<DetectedTextBlock> = emptyList()
    private var selectedBlockId: Int? = null
    private var lastResult: ScreenTranslationResult? = null
    private var lastSavedRecordId: Long = -1L
    private var isFavoriteCurrent: Boolean = false
    private var lastError: String? = null
    private var lastReplyTranslation: String? = null
    private var isReplyLoading: Boolean = false

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            Log.d(TAG, "MediaProjection stopped by user or system")
            stopReelsLoop()
            releaseProjectionResources()
            OverlayStateHolder.update {
                it.copy(
                    isCaptureReady = false,
                    isReelsAutoActive = false,
                    statusMessage = "Screen capture paused. Tap the bubble to re-enable."
                )
            }
            updateNotification()
        }

        override fun onCapturedContentResize(width: Int, height: Int) {
            if (width > 0 && height > 0 && (width != captureWidth || height != captureHeight)) {
                captureWidth = width
                captureHeight = height
                recreateVirtualDisplay()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        preferencesRepo = PreferencesRepository(applicationContext)
        translationRepo = TranslationRepository(AppDatabase.getInstance(applicationContext).translationDao())
        createNotificationChannel()

        serviceScope.launch {
            currentSettings = preferencesRepo.settingsFlow.first()
            activeDirection = currentSettings.defaultDirection
            preferencesRepo.settingsFlow.collect { updated ->
                val bubbleStyleChanged =
                    updated.bubbleSizeDp != currentSettings.bubbleSizeDp ||
                        updated.bubbleOpacity != currentSettings.bubbleOpacity ||
                        updated.bubbleColorPreset != currentSettings.bubbleColorPreset
                currentSettings = updated
                if (bubbleStyleChanged && bubbleView != null && !isBubbleHidden) {
                    rebuildBubbleView()
                }
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START_PROJECTION -> {
                startAsForegroundService()
                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                val resultData: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(EXTRA_RESULT_DATA)
                }

                if (resultCode == Activity.RESULT_OK && resultData != null) {
                    initMediaProjection(resultCode, resultData)
                    if (canDrawOverlays()) {
                        isBubbleHidden = false
                        showOrUpdateBubble()
                        OverlayStateHolder.update {
                            it.copy(
                                isRunning = true,
                                isBubbleHidden = false,
                                isBubbleMinimized = isBubbleMinimized,
                                isCaptureReady = true,
                                errorMessage = null,
                                statusMessage = "Floating translator active over apps"
                            )
                        }
                    } else {
                        OverlayStateHolder.update {
                            it.copy(
                                isRunning = false,
                                errorMessage = "Overlay permission required to display the floating button."
                            )
                        }
                        stopSelf()
                    }
                } else {
                    stopSelf()
                }
            }

            ACTION_TOGGLE_VISIBILITY -> {
                isBubbleHidden = !isBubbleHidden
                if (isBubbleHidden) {
                    removeBubble()
                    removeQuickMenu()
                } else if (canDrawOverlays()) {
                    showOrUpdateBubble()
                }
                OverlayStateHolder.update { it.copy(isBubbleHidden = isBubbleHidden) }
                updateNotification()
            }

            ACTION_MINIMIZE_BUBBLE -> {
                isBubbleMinimized = !isBubbleMinimized
                if (!isBubbleHidden && canDrawOverlays()) {
                    rebuildBubbleView()
                }
                OverlayStateHolder.update { it.copy(isBubbleMinimized = isBubbleMinimized) }
            }

            ACTION_TOGGLE_REELS -> toggleReelsAutoScan()

            ACTION_TRIGGER_SCAN -> triggerScreenTranslation(useFastSubtitleMode = isReelsAutoActive)

            ACTION_STOP_SERVICE -> {
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        stopReelsLoop()
        scanJob?.cancel()
        removeAllOverlays()
        releaseProjectionResources()
        ocrEngine.close()
        serviceScope.cancel()
        OverlayStateHolder.reset()
        super.onDestroy()
    }

    private fun startAsForegroundService() {
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun initMediaProjection(resultCode: Int, data: Intent) {
        releaseProjectionResources()
        val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val projection = manager.getMediaProjection(resultCode, data) ?: run {
            OverlayStateHolder.update {
                it.copy(isCaptureReady = false, errorMessage = "Unable to initialize screen capture.")
            }
            return
        }
        projection.registerCallback(projectionCallback, mainHandler)
        mediaProjection = projection
        updateDisplayMetrics()
        recreateVirtualDisplay()
    }

    private fun updateDisplayMetrics() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = windowManager.maximumWindowMetrics.bounds
            captureWidth = bounds.width().coerceAtLeast(320)
            captureHeight = bounds.height().coerceAtLeast(480)
            captureDensity = resources.displayMetrics.densityDpi
        } else {
            val dm = DisplayMetrics()
            val display = getSystemService(DisplayManager::class.java)
                ?.getDisplay(android.view.Display.DEFAULT_DISPLAY)
            @Suppress("DEPRECATION")
            display?.getRealMetrics(dm)
            captureWidth = dm.widthPixels.coerceAtLeast(320)
            captureHeight = dm.heightPixels.coerceAtLeast(480)
            captureDensity = dm.densityDpi.coerceAtLeast(160)
        }
    }

    private fun recreateVirtualDisplay() {
        virtualDisplay?.release()
        imageReader?.close()
        val projection = mediaProjection ?: return
        if (captureWidth <= 0 || captureHeight <= 0) updateDisplayMetrics()

        val reader = ImageReader.newInstance(
            captureWidth,
            captureHeight,
            PixelFormat.RGBA_8888,
            2
        )
        imageReader = reader
        virtualDisplay = projection.createVirtualDisplay(
            "ScreenLingoCapture",
            captureWidth,
            captureHeight,
            captureDensity,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            reader.surface,
            null,
            mainHandler
        )
    }

    private fun releaseProjectionResources() {
        runCatching { virtualDisplay?.release() }
        virtualDisplay = null
        runCatching { imageReader?.close() }
        imageReader = null
        runCatching {
            mediaProjection?.unregisterCallback(projectionCallback)
            mediaProjection?.stop()
        }
        mediaProjection = null
    }

    private fun showOrUpdateBubble() {
        if (!canDrawOverlays()) return
        if (bubbleView != null) return

        val screenW = resources.displayMetrics.widthPixels
        val screenH = resources.displayMetrics.heightPixels

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayWindowType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = screenW - OverlayUiFactory.dp(this@ScreenLingoService, currentSettings.bubbleSizeDp + 16)
            y = (screenH * 0.34f).toInt()
        }
        bubbleParams = params
        val view = OverlayUiFactory.createBubbleView(this, currentSettings, isBubbleMinimized)
        attachBubbleTouchListener(view, params)
        bubbleView = view
        runCatching { windowManager.addView(view, params) }
    }

    private fun rebuildBubbleView() {
        val oldParams = bubbleParams
        removeBubble()
        if (!canDrawOverlays()) return
        val params = oldParams ?: WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayWindowType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
        }
        bubbleParams = params
        val view = OverlayUiFactory.createBubbleView(this, currentSettings, isBubbleMinimized)
        attachBubbleTouchListener(view, params)
        bubbleView = view
        runCatching { windowManager.addView(view, params) }
    }

    private fun attachBubbleTouchListener(view: View, params: WindowManager.LayoutParams) {
        val touchSlop = ViewConfiguration.get(this).scaledTouchSlop
        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f
        var isDragging = false
        var longPressTriggered = false

        val longPressRunnable = Runnable {
            if (!isDragging) {
                longPressTriggered = true
                showQuickMenu()
            }
        }

        view.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    isDragging = false
                    longPressTriggered = false
                    mainHandler.postDelayed(longPressRunnable, 480L)
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - initialTouchX
                    val dy = event.rawY - initialTouchY
                    if (!isDragging && (abs(dx) > touchSlop || abs(dy) > touchSlop)) {
                        isDragging = true
                        mainHandler.removeCallbacks(longPressRunnable)
                    }
                    if (isDragging) {
                        params.x = (initialX + dx.toInt())
                            .coerceIn(0, resources.displayMetrics.widthPixels - OverlayUiFactory.dp(this, 44))
                        params.y = (initialY + dy.toInt())
                            .coerceIn(OverlayUiFactory.dp(this, 24), resources.displayMetrics.heightPixels - OverlayUiFactory.dp(this, 64))
                        runCatching { windowManager.updateViewLayout(view, params) }
                    }
                    true
                }

                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    mainHandler.removeCallbacks(longPressRunnable)
                    if (isDragging && currentSettings.autoSnapToEdge) {
                        val midX = resources.displayMetrics.widthPixels / 2
                        params.x = if (params.x < midX) {
                            OverlayUiFactory.dp(this, 6)
                        } else {
                            resources.displayMetrics.widthPixels - view.width - OverlayUiFactory.dp(this, 6)
                        }
                        runCatching { windowManager.updateViewLayout(view, params) }
                    } else if (!isDragging && !longPressTriggered && event.action == MotionEvent.ACTION_UP) {
                        if (isBubbleMinimized) {
                            isBubbleMinimized = false
                            rebuildBubbleView()
                            OverlayStateHolder.update { it.copy(isBubbleMinimized = false) }
                        } else {
                            triggerScreenTranslation(useFastSubtitleMode = isReelsAutoActive)
                        }
                    }
                    true
                }

                else -> false
            }
        }
    }

    private fun showQuickMenu() {
        removeQuickMenu()
        if (!canDrawOverlays()) return
        val menu = OverlayUiFactory.createQuickMenuView(
            context = this,
            isReelsAuto = isReelsAutoActive,
            onTranslateNow = {
                removeQuickMenu()
                triggerScreenTranslation(useFastSubtitleMode = false)
            },
            onToggleReels = {
                removeQuickMenu()
                toggleReelsAutoScan()
            },
            onFullScreen = {
                removeQuickMenu()
                val res = lastResult
                if (res != null) showFullScreenOverlay(res) else triggerScreenTranslation(false, forceFullScreen = true)
            },
            onMinimize = {
                removeQuickMenu()
                isBubbleMinimized = true
                rebuildBubbleView()
                OverlayStateHolder.update { it.copy(isBubbleMinimized = true) }
            },
            onHide = {
                removeQuickMenu()
                isBubbleHidden = true
                removeBubble()
                OverlayStateHolder.update { it.copy(isBubbleHidden = true) }
                updateNotification()
            },
            onCloseService = {
                stopSelf()
            },
            onDismissMenu = { removeQuickMenu() }
        )
        val params = WindowManager.LayoutParams(
            OverlayUiFactory.dp(this, 240),
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayWindowType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.CENTER
        }
        quickMenuView = menu
        runCatching { windowManager.addView(menu, params) }
    }

    private fun triggerScreenTranslation(
        useFastSubtitleMode: Boolean,
        forceFullScreen: Boolean = currentSettings.fullScreenOverlayDefault
    ) {
        if (mediaProjection == null || imageReader == null) {
            Toast.makeText(this, "Grant screen capture permission to translate.", Toast.LENGTH_SHORT).show()
            startActivity(ProjectionRequestActivity.createIntent(this))
            return
        }
        if (scanJob?.isActive == true) return

        scanJob = serviceScope.launch {
            lastError = null
            lastReplyTranslation = null
            selectedBlockId = null
            OverlayStateHolder.update { it.copy(isScanning = true, errorMessage = null) }

            if (!useFastSubtitleMode) {
                showTranslationPopup(isLoading = true)
            }

            // Temporarily hide our own overlays so OCR reads only the underlying app.
            val wasPopupVisible = popupView?.visibility == View.VISIBLE
            val wasFullScreenVisible = fullScreenView?.visibility == View.VISIBLE
            bubbleView?.visibility = View.INVISIBLE
            popupView?.visibility = View.INVISIBLE
            fullScreenView?.visibility = View.INVISIBLE
            delay(110L)

            val bitmap = captureFrameInMemory()

            bubbleView?.visibility = View.VISIBLE
            if (wasPopupVisible) popupView?.visibility = View.VISIBLE
            if (wasFullScreenVisible) fullScreenView?.visibility = View.VISIBLE

            if (bitmap == null) {
                lastError = "Could not capture the current frame. Try again in a moment."
                OverlayStateHolder.update { it.copy(isScanning = false, errorMessage = lastError) }
                showTranslationPopup(isLoading = false)
                return@launch
            }

            val protectedOrBlank = withContext(Dispatchers.Default) { ocrEngine.isScreenMostlyUniform(bitmap) }
            val blocks = try {
                if (protectedOrBlank) emptyList() else ocrEngine.recognizeTextBlocks(bitmap)
            } finally {
                // Privacy guarantee: immediately free screenshot memory, never write to disk.
                if (!bitmap.isRecycled) bitmap.recycle()
            }

            if (blocks.isEmpty()) {
                lastError = if (protectedOrBlank) {
                    "Screen appears protected (DRM/banking) or blank — no readable text captured."
                } else {
                    "No readable text detected on screen. Try tapping again when captions are visible."
                }
                detectedBlocks = emptyList()
                OverlayStateHolder.update {
                    it.copy(isScanning = false, lastDetectedBlocks = emptyList(), errorMessage = lastError)
                }
                if (!useFastSubtitleMode) showTranslationPopup(isLoading = false)
                return@launch
            }

            val signature = blocks.joinToString("|") { it.text.trim().lowercase() }
            if (useFastSubtitleMode && signature == lastSubtitleSignature) {
                // Avoid duplicate AI requests when Reels caption hasn't changed.
                OverlayStateHolder.update { it.copy(isScanning = false) }
                return@launch
            }
            lastSubtitleSignature = signature
            detectedBlocks = blocks

            val outcome = if (useFastSubtitleMode) {
                val combinedText = blocks.take(4).joinToString(" ") { it.text }
                translationEngine.translateSubtitleFast(combinedText, activeDirection, currentSettings.translationStyle)
            } else {
                translationEngine.translateBlocks(blocks, activeDirection, currentSettings.translationStyle)
            }

            when (outcome) {
                is TranslationOutcome.Success -> {
                    lastResult = outcome.result
                    isFavoriteCurrent = false
                    lastError = null
                    if (currentSettings.saveHistoryEnabled) {
                        lastSavedRecordId = translationRepo.save(
                            sourceText = outcome.result.combinedOriginal,
                            translatedText = outcome.result.combinedTranslation,
                            sourceLang = outcome.result.detectedSourceLanguage,
                            targetLang = outcome.result.targetLanguage,
                            mode = if (useFastSubtitleMode) "Reels Scan" else activeDirection.shortLabel
                        )
                    }
                    OverlayStateHolder.update {
                        it.copy(
                            isScanning = false,
                            lastDetectedBlocks = blocks,
                            lastResult = outcome.result,
                            errorMessage = null
                        )
                    }
                    if (forceFullScreen && !useFastSubtitleMode) {
                        showFullScreenOverlay(outcome.result)
                    } else {
                        showTranslationPopup(isLoading = false)
                    }
                }

                is TranslationOutcome.Error -> {
                    lastError = outcome.message
                    OverlayStateHolder.update { it.copy(isScanning = false, errorMessage = outcome.message) }
                    showTranslationPopup(isLoading = false)
                }
            }
        }
    }

    private fun translateSingleBlock(block: DetectedTextBlock?) {
        if (block == null) {
            selectedBlockId = null
            if (detectedBlocks.isNotEmpty()) {
                serviceScope.launch {
                    showTranslationPopup(isLoading = true)
                    when (val outcome = translationEngine.translateBlocks(detectedBlocks, activeDirection, currentSettings.translationStyle)) {
                        is TranslationOutcome.Success -> {
                            lastResult = outcome.result
                            lastError = null
                        }
                        is TranslationOutcome.Error -> lastError = outcome.message
                    }
                    showTranslationPopup(isLoading = false)
                }
            }
            return
        }

        selectedBlockId = block.id
        serviceScope.launch {
            showTranslationPopup(isLoading = true)
            when (val outcome = translationEngine.translateBlocks(listOf(block), activeDirection, currentSettings.translationStyle)) {
                is TranslationOutcome.Success -> {
                    lastResult = outcome.result
                    lastError = null
                    if (currentSettings.saveHistoryEnabled) {
                        lastSavedRecordId = translationRepo.save(
                            sourceText = outcome.result.combinedOriginal,
                            translatedText = outcome.result.combinedTranslation,
                            sourceLang = outcome.result.detectedSourceLanguage,
                            targetLang = outcome.result.targetLanguage,
                            mode = "Selected Area"
                        )
                    }
                }
                is TranslationOutcome.Error -> lastError = outcome.message
            }
            showTranslationPopup(isLoading = false)
        }
    }

    private fun translateReplyDraft(draft: String) {
        serviceScope.launch {
            isReplyLoading = true
            showTranslationPopup(isLoading = false)
            when (val outcome = translationEngine.translateText(draft, TranslationDirection.HI_TO_EN, currentSettings.translationStyle, isReplyMode = true)) {
                is TranslationOutcome.Success -> {
                    lastReplyTranslation = outcome.result.combinedTranslation
                    if (currentSettings.saveHistoryEnabled) {
                        translationRepo.save(
                            sourceText = draft,
                            translatedText = outcome.result.combinedTranslation,
                            sourceLang = "Hindi",
                            targetLang = "English",
                            mode = "Chat Reply"
                        )
                    }
                }
                is TranslationOutcome.Error -> {
                    lastReplyTranslation = null
                    lastError = outcome.message
                }
            }
            isReplyLoading = false
            showTranslationPopup(isLoading = false)
        }
    }

    private suspend fun captureFrameInMemory(): Bitmap? = withContext(Dispatchers.IO) {
        val reader = imageReader ?: return@withContext null
        val image = runCatching { reader.acquireLatestImage() }.getOrNull() ?: return@withContext null
        try {
            val plane = image.planes.firstOrNull() ?: return@withContext null
            val buffer = plane.buffer
            val pixelStride = plane.pixelStride
            val rowStride = plane.rowStride
            val rowPadding = rowStride - pixelStride * image.width
            val rawBitmap = Bitmap.createBitmap(
                image.width + rowPadding / pixelStride,
                image.height,
                Bitmap.Config.ARGB_8888
            )
            rawBitmap.copyPixelsFromBuffer(buffer)
            if (rowPadding == 0) {
                rawBitmap
            } else {
                val cropped = Bitmap.createBitmap(rawBitmap, 0, 0, image.width, image.height)
                rawBitmap.recycle()
                cropped
            }
        } catch (e: Exception) {
            Log.e(TAG, "Frame capture failed", e)
            null
        } finally {
            image.close()
        }
    }

    private fun toggleReelsAutoScan() {
        isReelsAutoActive = !isReelsAutoActive
        if (isReelsAutoActive) {
            lastSubtitleSignature = ""
            startReelsLoop()
            Toast.makeText(this, "Reels caption scan enabled (screen text only).", Toast.LENGTH_SHORT).show()
        } else {
            stopReelsLoop()
            Toast.makeText(this, "Reels caption scan paused.", Toast.LENGTH_SHORT).show()
        }
        OverlayStateHolder.update { it.copy(isReelsAutoActive = isReelsAutoActive) }
        updateNotification()
    }

    private fun startReelsLoop() {
        reelsJob?.cancel()
        reelsJob = serviceScope.launch {
            while (isReelsAutoActive) {
                triggerScreenTranslation(useFastSubtitleMode = true)
                delay(currentSettings.reelsCaptureIntervalSec.coerceIn(2, 10) * 1000L)
            }
        }
    }

    private fun stopReelsLoop() {
        isReelsAutoActive = false
        reelsJob?.cancel()
        reelsJob = null
    }

    private fun showTranslationPopup(isLoading: Boolean) {
        if (!canDrawOverlays()) return
        removeFullScreenOverlay()
        removePopup()

        val view = OverlayUiFactory.createTranslationPopupView(
            context = this,
            direction = activeDirection,
            isLoading = isLoading,
            isReelsAuto = isReelsAutoActive,
            isFavorite = isFavoriteCurrent,
            blocks = detectedBlocks,
            selectedBlockId = selectedBlockId,
            result = lastResult,
            errorMessage = lastError,
            replyResult = lastReplyTranslation,
            replyLoading = isReplyLoading,
            callbacks = OverlayUiFactory.PopupCallbacks(
                onClose = { removePopup() },
                onRescan = { triggerScreenTranslation(useFastSubtitleMode = false) },
                onSelectDirection = { dir ->
                    activeDirection = dir
                    if (detectedBlocks.isNotEmpty()) {
                        translateSingleBlock(detectedBlocks.find { it.id == selectedBlockId })
                    } else {
                        showTranslationPopup(isLoading = false)
                    }
                },
                onSelectBlock = { block -> translateSingleBlock(block) },
                onCopy = { text -> copyToClipboard(text) },
                onToggleFavorite = {
                    val id = lastSavedRecordId
                    if (id > 0L) {
                        isFavoriteCurrent = !isFavoriteCurrent
                        serviceScope.launch { translationRepo.setFavoriteById(id, isFavoriteCurrent) }
                        showTranslationPopup(isLoading = false)
                    } else if (lastResult != null) {
                        serviceScope.launch {
                            lastSavedRecordId = translationRepo.save(
                                sourceText = lastResult!!.combinedOriginal,
                                translatedText = lastResult!!.combinedTranslation,
                                sourceLang = lastResult!!.detectedSourceLanguage,
                                targetLang = lastResult!!.targetLanguage,
                                mode = activeDirection.shortLabel
                            )
                            isFavoriteCurrent = true
                            translationRepo.setFavoriteById(lastSavedRecordId, true)
                            showTranslationPopup(isLoading = false)
                        }
                    }
                },
                onToggleReels = {
                    toggleReelsAutoScan()
                    showTranslationPopup(isLoading = false)
                },
                onToggleFullScreen = {
                    lastResult?.let { showFullScreenOverlay(it) }
                },
                onTranslateReply = { draft -> translateReplyDraft(draft) },
                onMinimize = {
                    removePopup()
                    isBubbleMinimized = true
                    rebuildBubbleView()
                }
            )
        )

        val widthPx = (resources.displayMetrics.widthPixels * 0.92f).toInt()
        val params = WindowManager.LayoutParams(
            widthPx,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayWindowType(),
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            y = OverlayUiFactory.dp(this@ScreenLingoService, 36)
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        }

        popupView = view
        OverlayStateHolder.update { it.copy(isFullScreenMode = false) }
        runCatching { windowManager.addView(view, params) }
    }

    private fun showFullScreenOverlay(result: ScreenTranslationResult) {
        if (!canDrawOverlays()) return
        removePopup()
        removeFullScreenOverlay()

        val view = OverlayUiFactory.createFullScreenOverlayView(
            context = this,
            result = result,
            screenWidth = resources.displayMetrics.widthPixels,
            screenHeight = resources.displayMetrics.heightPixels,
            onCopyAll = { copyToClipboard(result.combinedTranslation) },
            onSwitchToPopup = { showTranslationPopup(isLoading = false) },
            onClose = { removeFullScreenOverlay() }
        )
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            overlayWindowType(),
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        )
        fullScreenView = view
        OverlayStateHolder.update { it.copy(isFullScreenMode = true) }
        runCatching { windowManager.addView(view, params) }
    }

    private fun copyToClipboard(text: String) {
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("ScreenLingo Translation", text))
        Toast.makeText(this, "Translation copied", Toast.LENGTH_SHORT).show()
    }

    private fun removeBubble() {
        bubbleView?.let { runCatching { windowManager.removeView(it) } }
        bubbleView = null
    }

    private fun removeQuickMenu() {
        quickMenuView?.let { runCatching { windowManager.removeView(it) } }
        quickMenuView = null
    }

    private fun removePopup() {
        popupView?.let { runCatching { windowManager.removeView(it) } }
        popupView = null
    }

    private fun removeFullScreenOverlay() {
        fullScreenView?.let { runCatching { windowManager.removeView(it) } }
        fullScreenView = null
    }

    private fun removeAllOverlays() {
        removeQuickMenu()
        removePopup()
        removeFullScreenOverlay()
        removeBubble()
    }

    private fun canDrawOverlays(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) Settings.canDrawOverlays(this) else true

    private fun overlayWindowType(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notification_channel_desc)
                setShowBadge(false)
            }
            getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
        }
    }

    private fun updateNotification() {
        getSystemService(NotificationManager::class.java)?.notify(NOTIFICATION_ID, buildNotification())
    }

    private fun buildNotification(): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            1,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val toggleVisIntent = servicePendingIntent(2, ACTION_TOGGLE_VISIBILITY)
        val reelsIntent = servicePendingIntent(3, ACTION_TOGGLE_REELS)
        val stopIntent = servicePendingIntent(4, ACTION_STOP_SERVICE)

        val contentText = if (isReelsAutoActive) {
            getString(R.string.notification_text_reels)
        } else {
            getString(R.string.notification_text_active)
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_info_details)
            .setContentTitle(getString(R.string.notification_title_active))
            .setContentText(contentText)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(openAppIntent)
            .addAction(
                0,
                getString(if (isBubbleHidden) R.string.notification_action_show else R.string.notification_action_hide),
                toggleVisIntent
            )
            .addAction(
                0,
                getString(if (isReelsAutoActive) R.string.notification_action_reels_on else R.string.notification_action_reels_off),
                reelsIntent
            )
            .addAction(0, getString(R.string.notification_action_stop), stopIntent)
            .build()
    }

    private fun servicePendingIntent(code: Int, action: String): PendingIntent =
        PendingIntent.getService(
            this,
            code,
            Intent(this, ScreenLingoService::class.java).apply { this.action = action },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
}
