package com.afksystem.agent

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.IBinder
import android.os.SystemClock
import android.util.DisplayMetrics
import android.view.WindowManager
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString.Companion.toByteString
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit

/**
 * User-authorized low-resolution live screen stream.
 * Frames are JPEG-encoded in memory and sent over authenticated WSS.
 * No video file or frame history is written to device storage.
 */
class ScreenCaptureService : Service() {
    companion object {
        const val ACTION_START = "com.afksystem.agent.action.START_CAPTURE"
        const val ACTION_STOP = "com.afksystem.agent.action.STOP_CAPTURE"
        const val EXTRA_RESULT_CODE = "projection_result_code"
        const val EXTRA_RESULT_DATA = "projection_result_data"
        private const val CHANNEL_ID = "afk_screen_capture"
        private const val NOTIFICATION_ID = 4101
        private const val TARGET_FPS = 5
        private const val JPEG_QUALITY = 72
        private const val MAX_FRAME_BYTES = 1024 * 1024
    }

    private var projection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var captureThread: HandlerThread? = null
    private var socket: WebSocket? = null
    private var httpClient: OkHttpClient? = null
    private var lastFrameAt = 0L
    @Volatile private var socketOpen = false
    @Volatile private var stoppedByUser = false
    private val reconnectHandler = Handler(Looper.getMainLooper())
    private var reconnectDelayMs = 1_000L
    private val reconnectTask = Runnable {
        if (!stoppedByUser && projection != null && !socketOpen) connectStream()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stoppedByUser = true
                stopCapture()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_START -> {
                if (projection != null) return START_NOT_STICKY
                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, 0)
                val resultData = if (Build.VERSION.SDK_INT >= 33) {
                    intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(EXTRA_RESULT_DATA)
                }
                if (resultData == null) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                stoppedByUser = false
                startCaptureForeground()
                beginProjection(resultCode, resultData)
                if (projection != null) connectStream()
            }
        }
        return START_NOT_STICKY
    }

    private fun startCaptureForeground() {
        val manager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Transmisión de pantalla", NotificationManager.IMPORTANCE_LOW)
            )
        }
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }
        val notification = builder
            .setContentTitle("AFK System está transmitiendo")
            .setContentText("Vídeo en vivo activo · 5 FPS · pulsa Detener en la aplicación para finalizar")
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setOngoing(true)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun connectStream() {
        val prefs = getSharedPreferences("afk_system", Context.MODE_PRIVATE)
        val base = prefs.getString("server_url", null)?.trimEnd('/') ?: return
        val deviceId = prefs.getString("device_id", null) ?: return
        val token = prefs.getString("device_token", null) ?: return
        val wsBase = when {
            base.startsWith("https://") -> "wss://" + base.removePrefix("https://")
            base.startsWith("http://") -> "ws://" + base.removePrefix("http://")
            else -> return
        }
        val client = OkHttpClient.Builder()
            .pingInterval(20, TimeUnit.SECONDS)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.MILLISECONDS)
            .build()
        httpClient = client
        val request = Request.Builder()
            .url("$wsBase/v1/stream/device/$deviceId")
            .header("Authorization", "Bearer $token")
            .build()
        socket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                if (socket !== webSocket) return
                socketOpen = true
                reconnectDelayMs = 1_000L
                reconnectHandler.removeCallbacks(reconnectTask)
            }
            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                if (socket === webSocket) socketOpen = false
            }
            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (socket === webSocket) {
                    socketOpen = false
                    scheduleReconnect()
                }
            }
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if (socket === webSocket) {
                    socketOpen = false
                    scheduleReconnect()
                }
            }
        })
    }

    private fun scheduleReconnect() {
        if (stoppedByUser || projection == null) return
        reconnectHandler.removeCallbacks(reconnectTask)
        reconnectHandler.postDelayed(reconnectTask, reconnectDelayMs)
        reconnectDelayMs = (reconnectDelayMs * 2).coerceAtMost(30_000L)
    }

    private fun beginProjection(resultCode: Int, resultData: Intent) {
        val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val mediaProjection = manager.getMediaProjection(resultCode, resultData) ?: run {
            stopCapture(); stopSelf(); return
        }
        projection = mediaProjection

        val thread = HandlerThread("AfkLiveVideo").also { it.start() }
        captureThread = thread
        val handler = Handler(thread.looper)

        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        (getSystemService(Context.WINDOW_SERVICE) as WindowManager).defaultDisplay.getRealMetrics(metrics)

        val sourceWidth = metrics.widthPixels.coerceAtLeast(1)
        val width = sourceWidth.coerceAtMost(720)
        val height = (metrics.heightPixels * (width.toFloat() / sourceWidth)).toInt().coerceAtLeast(1)
        val reader = ImageReader.newInstance(width, height, android.graphics.PixelFormat.RGBA_8888, 3)
        imageReader = reader
        reader.setOnImageAvailableListener({ source ->
            val image = source.acquireLatestImage() ?: return@setOnImageAvailableListener
            try {
                val now = SystemClock.elapsedRealtime()
                if (now - lastFrameAt < 1000L / TARGET_FPS) return@setOnImageAvailableListener
                lastFrameAt = now
                if (socketOpen && (socket?.queueSize() ?: Long.MAX_VALUE) < MAX_FRAME_BYTES) {
                    encodeAndSend(image)
                }
            } finally {
                image.close()
            }
        }, handler)

        mediaProjection.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() {
                stopCapture()
                stopSelf()
            }
        }, handler)

        virtualDisplay = mediaProjection.createVirtualDisplay(
            "AFK-System-Live-Stream", width, height, metrics.densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, reader.surface, null, handler
        )
    }

    private fun encodeAndSend(image: Image) {
        try {
            val plane = image.planes[0]
            val pixelStride = plane.pixelStride
            val rowStride = plane.rowStride
            val paddedWidth = rowStride / pixelStride
            val paddedBitmap = Bitmap.createBitmap(paddedWidth, image.height, Bitmap.Config.ARGB_8888)
            val buffer = plane.buffer
            buffer.rewind()
            paddedBitmap.copyPixelsFromBuffer(buffer)
            val frame = if (paddedWidth == image.width) paddedBitmap else
                Bitmap.createBitmap(paddedBitmap, 0, 0, image.width, image.height)
            val output = ByteArrayOutputStream()
            frame.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, output)
            val bytes = output.toByteArray()
            if (frame !== paddedBitmap) frame.recycle()
            paddedBitmap.recycle()
            if (bytes.size in 1..MAX_FRAME_BYTES) socket?.send(bytes.toByteString())
        } catch (_: Exception) {
            // A dropped frame is preferable to blocking capture or growing memory use.
        }
    }

    private fun stopCapture() {
        reconnectHandler.removeCallbacks(reconnectTask)
        socketOpen = false
        try {
            socket?.close(1000, "Capture stopped by user")
            socket = null
            httpClient?.dispatcher?.executorService?.shutdown()
            httpClient = null
            virtualDisplay?.release()
            virtualDisplay = null
            imageReader?.setOnImageAvailableListener(null, null)
            imageReader?.close()
            imageReader = null
            projection?.stop()
            projection = null
            captureThread?.quitSafely()
            captureThread = null
        } catch (_: Exception) {
            // Android can revoke MediaProjection at any time.
        }
        stopForeground(STOP_FOREGROUND_REMOVE)
    }

    override fun onDestroy() {
        stopCapture()
        super.onDestroy()
    }
}
