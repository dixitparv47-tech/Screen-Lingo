package com.example.service

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import androidx.core.content.ContextCompat

/**
 * Translucent helper activity that requests MediaProjection consent when the user taps
 * the floating button after a previous capture session was stopped or expired.
 */
class ProjectionRequestActivity : Activity() {

    private var requested = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null && !requested) {
            requested = true
            val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            @Suppress("DEPRECATION")
            startActivityForResult(manager.createScreenCaptureIntent(), REQUEST_CODE_PROJECTION)
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_CODE_PROJECTION) {
            if (resultCode == RESULT_OK && data != null) {
                val startIntent = Intent(this, ScreenLingoService::class.java).apply {
                    action = ScreenLingoService.ACTION_START_PROJECTION
                    putExtra(ScreenLingoService.EXTRA_RESULT_CODE, resultCode)
                    putExtra(ScreenLingoService.EXTRA_RESULT_DATA, data)
                }
                ContextCompat.startForegroundService(this, startIntent)
            } else {
                OverlayStateHolder.update {
                    it.copy(
                        isCaptureReady = false,
                        errorMessage = "Screen capture permission was declined. Tap Start to try again."
                    )
                }
            }
        }
        finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
    }

    companion object {
        private const val REQUEST_CODE_PROJECTION = 4092

        fun createIntent(context: Context): Intent =
            Intent(context, ProjectionRequestActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
    }
}
