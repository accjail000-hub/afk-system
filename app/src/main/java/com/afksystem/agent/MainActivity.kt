package com.afksystem.agent

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {
    companion object { private const val REQUEST_SCREEN_CAPTURE = 7301 }
    private lateinit var statusText: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(32, 48, 32, 32)
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }
        val title = TextView(this).apply {
            text = getString(R.string.app_name); textSize = 28f; gravity = Gravity.CENTER
        }
        val subtitle = TextView(this).apply {
            text = getString(R.string.app_subtitle); textSize = 16f; gravity = Gravity.CENTER
            setPadding(0, 12, 0, 24)
        }
        val disclosure = TextView(this).apply {
            text = getString(R.string.privacy_summary)
            textSize = 14f
            setPadding(4, 8, 4, 16)
        }
        statusText = TextView(this).apply {
            textSize = 16f; gravity = Gravity.CENTER; setPadding(8, 16, 8, 24)
            text = getString(R.string.capture_not_started)
        }
        val captureButton = Button(this).apply {
            text = getString(R.string.start_capture)
            setOnClickListener { requestScreenCapture() }
        }
        val stopButton = Button(this).apply {
            text = getString(R.string.stop_capture)
            setOnClickListener {
                startService(Intent(this@MainActivity, ScreenCaptureService::class.java).apply {
                    action = ScreenCaptureService.ACTION_STOP
                })
                statusText.text = getString(R.string.capture_stopped)
            }
        }
        val refreshButton = Button(this).apply {
            text = getString(R.string.refresh_status)
            setOnClickListener { refreshStatus() }
        }
        root.addView(title); root.addView(subtitle); root.addView(disclosure)
        root.addView(statusText); root.addView(captureButton); root.addView(stopButton)
        root.addView(refreshButton)
        setContentView(root)
        refreshStatus()
    }

    private fun requestScreenCapture() {
        val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        startActivityForResult(manager.createScreenCaptureIntent(), REQUEST_SCREEN_CAPTURE)
    }

    @Deprecated("Deprecated by Android; retained for broad device compatibility.")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQUEST_SCREEN_CAPTURE) return
        if (resultCode != RESULT_OK || data == null) {
            statusText.text = getString(R.string.capture_permission_denied)
            return
        }
        val serviceIntent = Intent(this, ScreenCaptureService::class.java).apply {
            action = ScreenCaptureService.ACTION_START
            putExtra(ScreenCaptureService.EXTRA_RESULT_CODE, resultCode)
            putExtra(ScreenCaptureService.EXTRA_RESULT_DATA, data)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(serviceIntent)
        else startService(serviceIntent)
        statusText.text = getString(R.string.capture_running_local)
    }

    override fun onResume() {
        super.onResume()
        if (::statusText.isInitialized) refreshStatus()
    }

    private fun refreshStatus() {
        if (statusText.text == getString(R.string.capture_not_started)) {
            statusText.text = getString(R.string.capture_not_started)
        }
    }
}
