package com.afksystem.agent

import android.app.Activity
import android.app.AlertDialog
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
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
        val settingsButton = Button(this).apply {
            text = getString(R.string.enable_accessibility)
            setOnClickListener { showAccessibilityDisclosure() }
        }
        val refreshButton = Button(this).apply {
            text = getString(R.string.refresh_status)
            setOnClickListener { refreshStatus() }
        }
        root.addView(title); root.addView(subtitle); root.addView(disclosure)
        root.addView(statusText); root.addView(captureButton); root.addView(stopButton)
        root.addView(settingsButton); root.addView(refreshButton)
        setContentView(root)
        refreshStatus()
    }

    private fun showAccessibilityDisclosure() {
        AlertDialog.Builder(this)
            .setTitle(R.string.accessibility_disclosure_title)
            .setMessage(R.string.accessibility_disclosure_message)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.continue_to_settings) { _, _ ->
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
            .show()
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
        val component = ComponentName(this, RemoteAccessibilityService::class.java).flattenToString()
        val enabled = Settings.Secure.getString(contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
            .split(':').any { it.equals(component, ignoreCase = true) }
        if (statusText.text == getString(R.string.capture_not_started) ||
            statusText.text == getString(R.string.accessibility_enabled) ||
            statusText.text == getString(R.string.accessibility_disabled)) {
            statusText.text = getString(if (enabled) R.string.accessibility_enabled
                else R.string.accessibility_disabled)
        }
    }
}
