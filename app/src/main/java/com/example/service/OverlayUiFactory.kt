package com.example.service

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import com.example.R
import com.example.model.AppSettings
import com.example.model.DetectedTextBlock
import com.example.model.ScreenTranslationResult
import com.example.model.TranslationDirection

/**
 * Modular View builder for WindowManager system overlays:
 * movable floating bubble, quick action strip, compact/chat translation popup,
 * and full-screen positioned translation overlay.
 */
object OverlayUiFactory {

    fun dp(context: Context, value: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            context.resources.displayMetrics
        ).toInt()

    fun createBubbleView(
        context: Context,
        settings: AppSettings,
        minimized: Boolean
    ): View {
        val startColor = settings.bubbleColorPreset.startHex.toInt()
        val endColor = settings.bubbleColorPreset.endHex.toInt()

        if (minimized) {
            return LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                alpha = (settings.bubbleOpacity * 0.9f).coerceIn(0.45f, 1f)
                background = GradientDrawable(
                    GradientDrawable.Orientation.TOP_BOTTOM,
                    intArrayOf(startColor, endColor)
                ).apply {
                    cornerRadius = dp(context, 14).toFloat()
                    setStroke(dp(context, 1), Color.argb(120, 255, 255, 255))
                }
                val padH = dp(context, 6)
                val padV = dp(context, 14)
                setPadding(padH, padV, padH, padV)
                contentDescription = context.getString(R.string.cd_floating_bubble)

                addView(TextView(context).apply {
                    text = "अ"
                    setTextColor(Color.WHITE)
                    textSize = 14f
                    typeface = Typeface.DEFAULT_BOLD
                    gravity = Gravity.CENTER
                })
            }
        }

        val sizePx = dp(context, settings.bubbleSizeDp.coerceIn(48, 72))
        return FrameLayout(context).apply {
            alpha = settings.bubbleOpacity.coerceIn(0.45f, 1f)
            layoutParams = LinearLayout.LayoutParams(sizePx, sizePx)
            elevation = dp(context, 10).toFloat()
            contentDescription = context.getString(R.string.cd_floating_bubble)
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(startColor, endColor)
            ).apply {
                shape = GradientDrawable.OVAL
                setStroke(dp(context, 2), Color.argb(150, 255, 255, 255))
            }

            addView(ImageView(context).apply {
                setImageResource(android.R.drawable.ic_menu_search)
                setColorFilter(Color.WHITE)
                visibility = View.GONE
            })

            addView(LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
                addView(TextView(context).apply {
                    text = "A↔अ"
                    setTextColor(Color.WHITE)
                    textSize = if (settings.bubbleSizeDp >= 60) 13f else 11.5f
                    typeface = Typeface.DEFAULT_BOLD
                    gravity = Gravity.CENTER
                })
            })
        }
    }

    fun createQuickMenuView(
        context: Context,
        isReelsAuto: Boolean,
        onTranslateNow: () -> Unit,
        onToggleReels: () -> Unit,
        onFullScreen: () -> Unit,
        onMinimize: () -> Unit,
        onHide: () -> Unit,
        onCloseService: () -> Unit,
        onDismissMenu: () -> Unit
    ): View {
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            val pad = dp(context, 10)
            setPadding(pad, pad, pad, pad)
            background = cardBackground(context, dark = true, radiusDp = 18)
            elevation = dp(context, 12).toFloat()

            addView(headerRow(context, "Quick Controls", onDismissMenu))

            val row1 = horizontalRow(context, topMarginDp = 6)
            row1.addView(chipButton(context, "Scan Now", accent = true, onClick = onTranslateNow))
            row1.addView(
                chipButton(
                    context,
                    if (isReelsAuto) "Pause Reels" else "Reels Auto",
                    accent = isReelsAuto,
                    onClick = onToggleReels
                )
            )
            addView(row1)

            val row2 = horizontalRow(context, topMarginDp = 6)
            row2.addView(chipButton(context, "Full Screen", accent = false, onClick = onFullScreen))
            row2.addView(chipButton(context, "Minimize", accent = false, onClick = onMinimize))
            addView(row2)

            val row3 = horizontalRow(context, topMarginDp = 6)
            row3.addView(chipButton(context, "Hide Bubble", accent = false, onClick = onHide))
            row3.addView(chipButton(context, "Stop Service", accent = false, danger = true, onClick = onCloseService))
            addView(row3)
        }
    }

    data class PopupCallbacks(
        val onClose: () -> Unit,
        val onRescan: () -> Unit,
        val onSelectDirection: (TranslationDirection) -> Unit,
        val onSelectBlock: (DetectedTextBlock?) -> Unit,
        val onCopy: (String) -> Unit,
        val onToggleFavorite: () -> Unit,
        val onToggleReels: () -> Unit,
        val onToggleFullScreen: () -> Unit,
        val onTranslateReply: (String) -> Unit,
        val onMinimize: () -> Unit
    )

    fun createTranslationPopupView(
        context: Context,
        direction: TranslationDirection,
        isLoading: Boolean,
        isReelsAuto: Boolean,
        isFavorite: Boolean,
        blocks: List<DetectedTextBlock>,
        selectedBlockId: Int?,
        result: ScreenTranslationResult?,
        errorMessage: String?,
        replyResult: String?,
        replyLoading: Boolean,
        callbacks: PopupCallbacks
    ): View {
        var showReplyComposer = replyResult != null || replyLoading

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            val pad = dp(context, 14)
            setPadding(pad, pad, pad, pad)
            background = cardBackground(context, dark = true, radiusDp = 22)
            elevation = dp(context, 16).toFloat()
        }

        // Top Bar (draggable handle area)
        val badgeText = when {
            result != null -> "ScreenLingo • ${result.detectedSourceLanguage} → ${result.targetLanguage}"
            else -> "ScreenLingo • ${direction.shortLabel}"
        }
        val topBar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(TextView(context).apply {
                text = badgeText
                setTextColor(Color.parseColor("#22D3EE"))
                textSize = 13f
                typeface = Typeface.DEFAULT_BOLD
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            addView(miniIconButton(context, "—", "Minimize bubble", callbacks.onMinimize))
            addView(miniIconButton(context, "✕", context.getString(R.string.cd_close_overlay), callbacks.onClose))
        }
        root.addView(topBar)

        // Direction switcher pills
        val dirRow = horizontalRow(context, topMarginDp = 8)
        TranslationDirection.entries.forEach { dir ->
            dirRow.addView(
                chipButton(
                    context = context,
                    label = dir.shortLabel,
                    accent = dir == direction,
                    onClick = { callbacks.onSelectDirection(dir) }
                )
            )
        }
        root.addView(dirRow)

        // Detected area selector chips when multiple areas exist
        if (blocks.size > 1) {
            val scroll = HorizontalScrollView(context).apply {
                isHorizontalScrollBarEnabled = false
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(context, 8) }
            }
            val blockRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            blockRow.addView(
                chipButton(
                    context = context,
                    label = "All (${blocks.size})",
                    accent = selectedBlockId == null,
                    onClick = { callbacks.onSelectBlock(null) }
                )
            )
            blocks.take(8).forEach { block ->
                val preview = block.text.replace("\n", " ").take(16).let {
                    if (block.text.length > 16) "$it…" else it
                }
                blockRow.addView(
                    chipButton(
                        context = context,
                        label = "${block.id}: $preview",
                        accent = selectedBlockId == block.id,
                        onClick = { callbacks.onSelectBlock(block) }
                    )
                )
            }
            scroll.addView(blockRow)
            root.addView(scroll)
        }

        // Scrollable translation body
        val bodyScroll = ScrollView(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(context, 10)
            }
        }
        val body = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }

        when {
            isLoading -> {
                val loadingRow = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(context, 4), dp(context, 12), dp(context, 4), dp(context, 12))
                }
                loadingRow.addView(ProgressBar(context).apply {
                    val s = dp(context, 22)
                    layoutParams = LinearLayout.LayoutParams(s, s).apply { marginEnd = dp(context, 10) }
                })
                loadingRow.addView(TextView(context).apply {
                    text = "Reading screen text & translating…"
                    setTextColor(Color.parseColor("#CBD5E1"))
                    textSize = 14f
                })
                body.addView(loadingRow)
            }

            errorMessage != null -> {
                body.addView(TextView(context).apply {
                    text = errorMessage
                    setTextColor(Color.parseColor("#FDA4AF"))
                    textSize = 13.5f
                    setPadding(dp(context, 8), dp(context, 10), dp(context, 8), dp(context, 10))
                    background = GradientDrawable().apply {
                        cornerRadius = dp(context, 12).toFloat()
                        setColor(Color.parseColor("#2A1520"))
                    }
                })
            }

            result != null -> {
                // Translated primary text
                body.addView(TextView(context).apply {
                    text = result.combinedTranslation
                    setTextColor(Color.WHITE)
                    textSize = 16.5f
                    setLineSpacing(dp(context, 3).toFloat(), 1f)
                    setTextIsSelectable(true)
                    setPadding(dp(context, 10), dp(context, 10), dp(context, 10), dp(context, 10))
                    background = GradientDrawable().apply {
                        cornerRadius = dp(context, 14).toFloat()
                        setColor(Color.parseColor("#131D2E"))
                        setStroke(dp(context, 1), Color.parseColor("#26354D"))
                    }
                })

                // Original snippet (compact)
                body.addView(TextView(context).apply {
                    text = result.combinedOriginal
                    setTextColor(Color.parseColor("#94A3B8"))
                    textSize = 12f
                    maxLines = 4
                    ellipsize = TextUtils.TruncateAt.END
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = dp(context, 6) }
                })

                if (!result.note.isNullOrBlank()) {
                    body.addView(TextView(context).apply {
                        text = "Tone: ${result.note}"
                        setTextColor(Color.parseColor("#67E8F9"))
                        textSize = 11.5f
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply { topMargin = dp(context, 4) }
                    })
                }
            }
        }

        // Inline Reply Translator (Hindi → English)
        val replyBox = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            visibility = if (showReplyComposer) View.VISIBLE else View.GONE
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(context, 10) }
            setPadding(dp(context, 10), dp(context, 10), dp(context, 10), dp(context, 10))
            background = GradientDrawable().apply {
                cornerRadius = dp(context, 14).toFloat()
                setColor(Color.parseColor("#111927"))
                setStroke(dp(context, 1), Color.parseColor("#334155"))
            }
        }

        replyBox.addView(TextView(context).apply {
            text = "Reply Translator (Hindi → English)"
            setTextColor(Color.parseColor("#A5B4FC"))
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
        })

        val replyInput = EditText(context).apply {
            hint = "Type Hindi/Hinglish reply…"
            setHintTextColor(Color.parseColor("#64748B"))
            setTextColor(Color.WHITE)
            textSize = 13.5f
            maxLines = 3
            background = null
            setPadding(0, dp(context, 6), 0, dp(context, 6))
        }
        replyBox.addView(replyInput)

        replyBox.addView(Button(context).apply {
            text = if (replyLoading) "Translating…" else "Convert to English Reply"
            isEnabled = !replyLoading
            isAllCaps = false
            textSize = 12.5f
            setTextColor(Color.parseColor("#04111D"))
            background = GradientDrawable().apply {
                cornerRadius = dp(context, 10).toFloat()
                setColor(Color.parseColor("#22D3EE"))
            }
            setOnClickListener {
                val draft = replyInput.text?.toString()?.trim().orEmpty()
                if (draft.isNotEmpty()) callbacks.onTranslateReply(draft)
            }
        })

        if (!replyResult.isNullOrBlank()) {
            replyBox.addView(TextView(context).apply {
                text = replyResult
                setTextColor(Color.parseColor("#6EE7B7"))
                textSize = 13.5f
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(context, 8) }
            })
            replyBox.addView(chipButton(context, "Copy Reply", accent = true) {
                callbacks.onCopy(replyResult)
            })
        }

        replyBox.addView(TextView(context).apply {
            text = "Never auto-sends. Copy & paste into your chat."
            setTextColor(Color.parseColor("#64748B"))
            textSize = 10.5f
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(context, 4) }
        })

        body.addView(replyBox)
        bodyScroll.addView(body)
        // Limit max scrollable body height so popup never overflows screen
        val maxBodyPx = (context.resources.displayMetrics.heightPixels * 0.36f).toInt()
        root.addView(bodyScroll, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            topMargin = dp(context, 8)
            bottomMargin = dp(context, 4)
        })
        var heightCapped = false
        bodyScroll.viewTreeObserver.addOnGlobalLayoutListener {
            if (!heightCapped && bodyScroll.height > maxBodyPx) {
                heightCapped = true
                val lp = bodyScroll.layoutParams
                lp.height = maxBodyPx
                bodyScroll.layoutParams = lp
            }
        }

        // Action Buttons Row 1
        val actionsRow1 = horizontalRow(context, topMarginDp = 8)
        actionsRow1.addView(
            chipButton(context, "Copy", accent = true) {
                result?.combinedTranslation?.let(callbacks.onCopy)
            }
        )
        actionsRow1.addView(
            chipButton(context, if (isFavorite) "Saved ★" else "Save ☆", accent = isFavorite) {
                callbacks.onToggleFavorite()
            }
        )
        actionsRow1.addView(
            chipButton(context, "Reply", accent = showReplyComposer) {
                showReplyComposer = !showReplyComposer
                replyBox.visibility = if (showReplyComposer) View.VISIBLE else View.GONE
            }
        )
        root.addView(actionsRow1)

        // Action Buttons Row 2
        val actionsRow2 = horizontalRow(context, topMarginDp = 6)
        actionsRow2.addView(chipButton(context, "Re-scan", accent = false, onClick = callbacks.onRescan))
        actionsRow2.addView(
            chipButton(
                context,
                if (isReelsAuto) "Pause Reels" else "Reels Auto",
                accent = isReelsAuto,
                onClick = callbacks.onToggleReels
            )
        )
        actionsRow2.addView(
            chipButton(context, "Full Overlay", accent = false, onClick = callbacks.onToggleFullScreen)
        )
        root.addView(actionsRow2)

        return root
    }

    fun createFullScreenOverlayView(
        context: Context,
        result: ScreenTranslationResult,
        screenWidth: Int,
        screenHeight: Int,
        onCopyAll: () -> Unit,
        onSwitchToPopup: () -> Unit,
        onClose: () -> Unit
    ): View {
        val container = FrameLayout(context).apply {
            setBackgroundColor(Color.argb(125, 6, 10, 18))
        }

        // Anchor each translated block near its detected screen coordinates
        result.blocks.forEach { block ->
            val bounds = block.bounds ?: return@forEach
            val leftPx = (bounds.left * screenWidth).toInt().coerceIn(dp(context, 8), screenWidth - dp(context, 120))
            val topPx = (bounds.top * screenHeight).toInt().coerceIn(dp(context, 64), screenHeight - dp(context, 96))
            val maxW = (screenWidth - leftPx - dp(context, 12)).coerceAtLeast(dp(context, 140))

            val label = TextView(context).apply {
                text = block.translated
                setTextColor(Color.WHITE)
                textSize = 13f
                maxWidth = maxW
                setPadding(dp(context, 8), dp(context, 5), dp(context, 8), dp(context, 5))
                background = GradientDrawable().apply {
                    cornerRadius = dp(context, 10).toFloat()
                    setColor(Color.argb(232, 12, 20, 34))
                    setStroke(dp(context, 1), Color.parseColor("#22D3EE"))
                }
                setOnClickListener { onCopyAll() }
            }
            val params = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                leftMargin = leftPx
                topMargin = topPx
            }
            container.addView(label, params)
        }

        // Floating Top Control Pill
        val topBar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(context, 12), dp(context, 8), dp(context, 12), dp(context, 8))
            background = cardBackground(context, dark = true, radiusDp = 24)
            addView(TextView(context).apply {
                text = "Full Overlay • ${result.targetLanguage}"
                setTextColor(Color.parseColor("#22D3EE"))
                textSize = 12.5f
                typeface = Typeface.DEFAULT_BOLD
                setPadding(0, 0, dp(context, 8), 0)
            })
            addView(chipButton(context, "Copy All", accent = true, onClick = onCopyAll))
            addView(chipButton(context, "Popup", accent = false, onClick = onSwitchToPopup))
            addView(chipButton(context, "Done", accent = false, danger = true, onClick = onClose))
        }
        container.addView(
            topBar,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP or Gravity.CENTER_HORIZONTAL
            ).apply { topMargin = dp(context, 40) }
        )

        return container
    }

    private fun headerRow(context: Context, title: String, onClose: () -> Unit): LinearLayout =
        LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(TextView(context).apply {
                text = title
                setTextColor(Color.parseColor("#22D3EE"))
                textSize = 12.5f
                typeface = Typeface.DEFAULT_BOLD
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            addView(miniIconButton(context, "✕", "Dismiss", onClose))
        }

    private fun horizontalRow(context: Context, topMarginDp: Int): LinearLayout =
        LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(context, topMarginDp) }
        }

    private fun miniIconButton(
        context: Context,
        symbol: String,
        desc: String,
        onClick: () -> Unit
    ): TextView = TextView(context).apply {
        text = symbol
        contentDescription = desc
        setTextColor(Color.parseColor("#CBD5E1"))
        textSize = 15f
        gravity = Gravity.CENTER
        minWidth = dp(context, 36)
        minHeight = dp(context, 36)
        setOnClickListener { onClick() }
    }

    private fun chipButton(
        context: Context,
        label: String,
        accent: Boolean,
        danger: Boolean = false,
        onClick: () -> Unit
    ): TextView = TextView(context).apply {
        text = label
        textSize = 12f
        gravity = Gravity.CENTER
        typeface = if (accent) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        setTextColor(
            when {
                danger -> Color.parseColor("#FDA4AF")
                accent -> Color.parseColor("#04111D")
                else -> Color.parseColor("#E2E8F0")
            }
        )
        background = GradientDrawable().apply {
            cornerRadius = dp(context, 12).toFloat()
            setColor(
                when {
                    danger -> Color.parseColor("#3B1622")
                    accent -> Color.parseColor("#22D3EE")
                    else -> Color.parseColor("#1E293B")
                }
            )
            setStroke(
                dp(context, 1),
                when {
                    danger -> Color.parseColor("#7F1D1D")
                    accent -> Color.parseColor("#67E8F9")
                    else -> Color.parseColor("#334155")
                }
            )
        }
        val padH = dp(context, 10)
        val padV = dp(context, 7)
        setPadding(padH, padV, padH, padV)
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { marginEnd = dp(context, 6) }
        setOnClickListener { onClick() }
    }

    private fun cardBackground(context: Context, dark: Boolean, radiusDp: Int): GradientDrawable =
        GradientDrawable().apply {
            cornerRadius = dp(context, radiusDp).toFloat()
            setColor(if (dark) Color.argb(244, 10, 15, 26) else Color.WHITE)
            setStroke(dp(context, 1), Color.parseColor("#2C3B54"))
        }
}
