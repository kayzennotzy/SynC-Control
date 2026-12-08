package com.sync.xxx

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.WindowManager
import android.view.animation.AccelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat

class DialogSpamService : Service() {

    companion object {
        const val ACTION_START = "com.sync.xxx.DIALOG_SPAM_START"
        const val ACTION_STOP  = "com.sync.xxx.DIALOG_SPAM_STOP"
        const val EXTRA_TEXT   = "text"
        const val CHANNEL_ID   = "dialog_spam_channel"
        const val NOTIF_ID     = 2
    }

    private var windowManager: WindowManager? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var spamRunnable: Runnable? = null
    private var pendingText: String? = null
    private var isReady = false

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context, intent: Intent) {
            when (intent.action) {
                ACTION_START -> {
                    val text = intent.getStringExtra(EXTRA_TEXT) ?: "Pesan!"
                    startSpam(text)
                }
                ACTION_STOP -> stopSpam()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        createNotificationChannel()

        val filter = IntentFilter().apply {
            addAction(ACTION_START)
            addAction(ACTION_STOP)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(receiver, filter, RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(receiver, filter)
        }

        isReady = true
        pendingText?.let {
            startSpam(it)
            pendingText = null
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        try {
            val notif = NotificationCompat.Builder(this, CHANNEL_ID)
                .setContentTitle("Dialog Spam Service")
                .setContentText("Berjalan di background")
                .setSmallIcon(android.R.drawable.ic_menu_info_details)
                .setPriority(NotificationCompat.PRIORITY_MIN)
                .build()

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else {
                startForeground(NOTIF_ID, notif)
            }
        } catch (e: Exception) {
            Log.e("DialogSpam", "startForeground error: ${e.message}")
        }
        return START_STICKY
    }

    private fun startSpam(text: String) {
        if (!isReady) {
            pendingText = text
            return
        }
        stopSpam()

        var count = 0
        spamRunnable = object : Runnable {
            override fun run() {
                if (count >= 7) {
                    stopSpam()
                    return
                }
                showSnackbar(text)
                count++
                mainHandler.postDelayed(this, 800L)
            }
        }
        mainHandler.post(spamRunnable!!)
    }

    private fun showSnackbar(text: String) {
        try {
            val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else
                @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_SYSTEM_ALERT

            val dp = resources.displayMetrics.density
            val screenW = resources.displayMetrics.widthPixels
            val margin = (16 * dp).toInt()

            val params = WindowManager.LayoutParams(
                screenW - (margin * 2),
                WindowManager.LayoutParams.WRAP_CONTENT,
                type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
                y = (80 * dp).toInt()
                x = 0
            }

            val container = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(
                    (16 * dp).toInt(),
                    (14 * dp).toInt(),
                    (16 * dp).toInt(),
                    (14 * dp).toInt()
                )
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#1C1C21"))
                    cornerRadius = 12f * dp
                }
                elevation = 12f * dp
            }

            val tv = TextView(this).apply {
                this.text = text
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setTextColor(Color.WHITE)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
                maxLines = 2
                ellipsize = android.text.TextUtils.TruncateAt.END
            }

            container.addView(tv)

            container.translationY = 200f
            container.alpha = 0f

            windowManager?.addView(container, params)

            container.animate()
                .translationY(0f)
                .alpha(1f)
                .setDuration(250)
                .setInterpolator(DecelerateInterpolator())
                .start()

            mainHandler.postDelayed({
                try {
                    container.animate()
                        .translationY(200f)
                        .alpha(0f)
                        .setDuration(200)
                        .setInterpolator(AccelerateInterpolator())
                        .withEndAction {
                            try { windowManager?.removeView(container) } catch (_: Exception) {}
                        }
                        .start()
                } catch (_: Exception) {
                    try { windowManager?.removeView(container) } catch (_: Exception) {}
                }
            }, 550L)

        } catch (e: Exception) {
            Log.e("DialogSpam", "showSnackbar: ${e.message}")
        }
    }

    private fun stopSpam() {
        spamRunnable?.let { mainHandler.removeCallbacks(it) }
        spamRunnable = null
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(
                CHANNEL_ID,
                "Dialog Spam Service",
                NotificationManager.IMPORTANCE_MIN
            ).apply {
                setSound(null, null)
                enableVibration(false)
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(ch)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        super.onDestroy()
        stopSpam()
        isReady = false
        try { unregisterReceiver(receiver) } catch (_: Exception) {}
    }
}
