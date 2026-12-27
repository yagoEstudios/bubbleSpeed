package com.speed.flotante

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.PixelFormat
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import kotlin.math.roundToInt

private const val KEY_X = "x"
private const val KEY_Y = "y"
private const val ACTION_STOP = "stop"
private const val GPS_TIMEOUT_MS = 5_000L

class OverlayService : Service(), LocationListener, SharedPreferences.OnSharedPreferenceChangeListener {

    companion object {
        var running = false
            private set
    }

    private val prefs by lazy { getSharedPreferences(PREFS, Context.MODE_PRIVATE) }
    private val windowManager by lazy { getSystemService(WindowManager::class.java) }
    private val locationManager by lazy { getSystemService(LocationManager::class.java) }
    private val handler = Handler(Looper.getMainLooper())
    private val limits = SpeedLimits()
    private lateinit var speedBubble: BubbleView
    private lateinit var limitBubble: BubbleView
    private lateinit var overlay: LinearLayout
    private var limit: Int? = null

    // Sin señal GPS (túnel) no dejamos congelada una velocidad antigua.
    private val clear = Runnable {
        speedBubble.text = "–"
        showLimit(null)
    }

    override fun onBind(intent: Intent?) = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) stopSelf()
        return START_NOT_STICKY
    }

    @SuppressLint("MissingPermission") // MainActivity lo comprueba antes de iniciar
    override fun onCreate() {
        super.onCreate()
        running = true
        startForeground(1, notification())
        showOverlay()
        prefs.registerOnSharedPreferenceChangeListener(this)
        locationManager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000, 0f, this)
    }

    override fun onDestroy() {
        running = false
        locationManager.removeUpdates(this)
        prefs.unregisterOnSharedPreferenceChangeListener(this)
        handler.removeCallbacks(clear)
        limits.close()
        windowManager.removeView(overlay)
        super.onDestroy()
    }

    override fun onLocationChanged(loc: Location) {
        speedBubble.text = (loc.speed * 3.6f).roundToInt().toString()
        showLimit(limits.update(loc))
        handler.removeCallbacks(clear)
        handler.postDelayed(clear, GPS_TIMEOUT_MS)
    }

    // Sin implementación por defecto antes de Android 11.
    override fun onProviderEnabled(provider: String) {}
    override fun onProviderDisabled(provider: String) {}
    @Deprecated("Deprecated in Java")
    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}

    override fun onSharedPreferenceChanged(p: SharedPreferences, key: String?) {
        if (key == KEY_SPEED_SIZE || key == KEY_LIMIT_SIZE || key == KEY_LIMIT_SIDE) applyLayout()
        if (key == KEY_MOVABLE) showLimit(limit)
    }

    /** Sin límite conocido la burbuja se oculta, salvo en modo mover, para poder colocarla. */
    private fun showLimit(value: Int?) {
        limit = value
        limitBubble.text = value?.toString() ?: "–"
        // INVISIBLE y no GONE: así la burbuja de velocidad no se mueve de su sitio.
        limitBubble.visibility =
            if (value != null || prefs.getBoolean(KEY_MOVABLE, true)) View.VISIBLE else View.INVISIBLE
    }

    private fun showOverlay() {
        speedBubble = BubbleView(this, isLimit = false)
        limitBubble = BubbleView(this, isLimit = true)
        overlay = LinearLayout(this).apply {
            gravity = Gravity.CENTER
        }
        applyLayout()
        showLimit(null)
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = prefs.getInt(KEY_X, 50)
            y = prefs.getInt(KEY_Y, resources.displayMetrics.heightPixels * 6 / 10)
        }
        makeDraggable(params)
        windowManager.addView(overlay, params)
    }

    private fun applyLayout() {
        val density = resources.displayMetrics.density
        fun px(dp: Int) = (dp * density).toInt()
        val speed = px(prefs.getInt(KEY_SPEED_SIZE, DEFAULT_SIZE))
        val limit = px(prefs.getInt(KEY_LIMIT_SIZE, DEFAULT_SIZE))
        val gap = px(2)
        val side = prefs.getInt(KEY_LIMIT_SIDE, SIDE_RIGHT)
        val limitParams = LinearLayout.LayoutParams(limit, limit).apply {
            when (side) {
                SIDE_LEFT -> rightMargin = gap
                SIDE_TOP -> bottomMargin = gap
                SIDE_BOTTOM -> topMargin = gap
                else -> leftMargin = gap
            }
        }
        overlay.removeAllViews()
        overlay.orientation =
            if (side == SIDE_TOP || side == SIDE_BOTTOM) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
        overlay.addView(speedBubble, LinearLayout.LayoutParams(speed, speed))
        overlay.addView(limitBubble, if (side == SIDE_LEFT || side == SIDE_TOP) 0 else 1, limitParams)
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun makeDraggable(params: WindowManager.LayoutParams) {
        var dx = 0f
        var dy = 0f
        overlay.setOnTouchListener { _: View, e: MotionEvent ->
            if (!prefs.getBoolean(KEY_MOVABLE, true)) return@setOnTouchListener false
            when (e.action) {
                MotionEvent.ACTION_DOWN -> {
                    dx = params.x - e.rawX
                    dy = params.y - e.rawY
                }
                MotionEvent.ACTION_MOVE -> {
                    val screen = resources.displayMetrics
                    params.x = (e.rawX + dx).toInt().coerceIn(0, maxOf(0, screen.widthPixels - overlay.width))
                    params.y = (e.rawY + dy).toInt().coerceIn(0, maxOf(0, screen.heightPixels - overlay.height))
                    windowManager.updateViewLayout(overlay, params)
                }
                MotionEvent.ACTION_UP -> prefs.edit().putInt(KEY_X, params.x).putInt(KEY_Y, params.y).apply()
            }
            true
        }
    }

    private fun notification(): Notification {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel("overlay", "bubbleSpeed activo", NotificationManager.IMPORTANCE_LOW)
        )
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val stop = PendingIntent.getService(
            this, 0, Intent(this, OverlayService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Builder(this, "overlay")
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .setContentTitle("bubbleSpeed activo")
            .setContentIntent(open)
            .addAction(Notification.Action.Builder(null, "Parar", stop).build())
            .build()
    }
}
