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
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class MainActivity : Activity() {
    companion object { private const val REQUEST_SCREEN_CAPTURE = 7301 }
    private lateinit var statusText: TextView
    private lateinit var serverInput: EditText
    private lateinit var codeInput: EditText
    private lateinit var nameInput: EditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("afk_system", Context.MODE_PRIVATE)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(28, 36, 28, 28)
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }
        val title = TextView(this).apply { text = getString(R.string.app_name); textSize = 28f; gravity = Gravity.CENTER }
        val subtitle = TextView(this).apply {
            text = "Transmisión remota de pantalla · 5 FPS · baja resolución"
            textSize = 15f; gravity = Gravity.CENTER; setPadding(0, 10, 0, 20)
        }
        val disclosure = TextView(this).apply {
            text = "La transmisión comienza únicamente después de autorizar la captura en Android. Mientras esté activa, la pantalla visible se envía cifrada mediante HTTPS/WSS al servidor que configures. Detén la captura cuando no quieras compartirla."
            textSize = 13f; setPadding(4, 8, 4, 16)
        }
        serverInput = EditText(this).apply {
            hint = "URL del servidor HTTPS"
            setSingleLine(true); setText(prefs.getString("server_url", ""))
        }
        codeInput = EditText(this).apply { hint = "Código de emparejamiento"; setSingleLine(true) }
        nameInput = EditText(this).apply { hint = "Nombre del dispositivo"; setSingleLine(true); setText("Samsung Galaxy A04s") }
        val pairButton = Button(this).apply {
            text = "VINCULAR CON EL SERVIDOR"
            setOnClickListener { pairDevice() }
        }
        statusText = TextView(this).apply {
            textSize = 15f; gravity = Gravity.CENTER; setPadding(8, 12, 8, 16)
            text = if (prefs.getString("device_token", null) != null) "Dispositivo vinculado" else "Dispositivo sin vincular"
        }
        val captureButton = Button(this).apply {
            text = "INICIAR TRANSMISIÓN"
            setOnClickListener {
                val current = getSharedPreferences("afk_system", Context.MODE_PRIVATE)
                if (current.getString("device_token", null).isNullOrBlank() ||
                    current.getString("server_url", null).isNullOrBlank()) {
                    Toast.makeText(this@MainActivity, "Primero vincula el dispositivo con el servidor.", Toast.LENGTH_LONG).show()
                } else requestScreenCapture()
            }
        }
        val stopButton = Button(this).apply {
            text = "DETENER TRANSMISIÓN"
            setOnClickListener {
                startService(Intent(this@MainActivity, ScreenCaptureService::class.java).apply {
                    action = ScreenCaptureService.ACTION_STOP
                })
                statusText.text = "Transmisión detenida."
            }
        }
        root.addView(title); root.addView(subtitle); root.addView(disclosure)
        root.addView(serverInput); root.addView(codeInput); root.addView(nameInput)
        root.addView(pairButton); root.addView(statusText); root.addView(captureButton); root.addView(stopButton)
        setContentView(root)
    }

    private fun pairDevice() {
        val base = serverInput.text.toString().trim().trimEnd('/')
        val code = codeInput.text.toString().trim()
        val name = nameInput.text.toString().trim().ifBlank { "Android device" }
        if (!base.startsWith("https://") || code.isBlank()) {
            Toast.makeText(this, "Introduce la URL HTTPS y el código de emparejamiento.", Toast.LENGTH_LONG).show()
            return
        }
        statusText.text = "Vinculando dispositivo…"
        Thread {
            try {
                val client = OkHttpClient.Builder().callTimeout(20, TimeUnit.SECONDS).build()
                val body = JSONObject().put("code", code).put("device_name", name)
                    .toString().toRequestBody("application/json; charset=utf-8".toMediaType())
                val request = Request.Builder().url("$base/v1/devices/pair").post(body).build()
                client.newCall(request).execute().use { response ->
                    val responseText = response.body?.string().orEmpty()
                    if (!response.isSuccessful) throw IllegalStateException("Servidor ${response.code}: $responseText")
                    val data = JSONObject(responseText)
                    getSharedPreferences("afk_system", Context.MODE_PRIVATE).edit()
                        .putString("server_url", base)
                        .putString("device_id", data.getString("device_id"))
                        .putString("device_token", data.getString("device_token"))
                        .apply()
                    runOnUiThread {
                        codeInput.text.clear()
                        statusText.text = "Dispositivo vinculado correctamente."
                        Toast.makeText(this, "Vinculación completada.", Toast.LENGTH_LONG).show()
                    }
                }
            } catch (e: Exception) {
                runOnUiThread { statusText.text = "Error de vinculación: ${e.message}" }
            }
        }.start()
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
            statusText.text = "No se concedió permiso para compartir la pantalla."
            return
        }
        val serviceIntent = Intent(this, ScreenCaptureService::class.java).apply {
            action = ScreenCaptureService.ACTION_START
            putExtra(ScreenCaptureService.EXTRA_RESULT_CODE, resultCode)
            putExtra(ScreenCaptureService.EXTRA_RESULT_DATA, data)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(serviceIntent)
        else startService(serviceIntent)
        statusText.text = "Transmisión iniciada. Mantén visible la notificación de AFK System."
    }
}
