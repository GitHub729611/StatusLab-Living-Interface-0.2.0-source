package com.statuslab.living

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.BatteryManager
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import de.robv.android.xposed.XposedBridge

/** Charging capsule with sticky battery-state polling fallback. */
internal object ChargingCapsule {
    private const val STATUS_BAR_SUB_PANEL_TYPE = 2017
    private const val POLL_INTERVAL_MS = 500L
    @Volatile private var installed = false
    private var pill: TextView? = null
    private var disconnectToken = 0

    fun install(context: Context) {
        if (installed) return
        installed = true
        try {
            // Use the hooked Application context directly. On this HyperOS build,
            // applicationContext unexpectedly returns null inside SystemUI.
            val app: Context = context
            val wm = app.getSystemService(Context.WINDOW_SERVICE) as WindowManager
            val view = TextView(app).apply {
                textSize = 12f
                setTextColor(Color.WHITE)
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                gravity = Gravity.CENTER
                setPadding(dp(app, 16), dp(app, 8), dp(app, 16), dp(app, 8))
                background = GradientDrawable().apply {
                    setColor(Color.argb(224, 24, 31, 43))
                    cornerRadius = dp(app, 28).toFloat()
                    setStroke(dp(app, 1), Color.argb(115, 210, 232, 255))
                }
                visibility = View.GONE
                alpha = 0f
            }
            pill = view
            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                STATUS_BAR_SUB_PANEL_TYPE,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                y = dp(app, 7)
                title = "StatusLabChargingCapsule"
            }
            wm.addView(view, params)

            fun show(text: String) {
                val target = pill ?: return
                target.animate().cancel()
                target.text = text
                target.visibility = View.VISIBLE
                target.alpha = 1f
                target.scaleX = 1f
                target.scaleY = 1f
            }

            fun hide() {
                val target = pill ?: return
                if (target.visibility == View.VISIBLE) {
                    target.animate().cancel()
                    target.animate().alpha(0f).setDuration(180).withEndAction {
                        target.visibility = View.GONE
                    }.start()
                }
            }

            var lastPlugged: Boolean? = null

            fun showDisconnected() {
                val token = ++disconnectToken
                show("↗ 已断开充电")
                val target = pill ?: return
                target.postDelayed({
                    if (token == disconnectToken) hide()
                }, 1800L)
                XposedBridge.log("StatusLab: unplug transition detected.")
            }

            fun samplePowerState(source: String) {
                val sticky = app.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
                val level = sticky?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
                // Use EXTRA_PLUGGED only: EXTRA_STATUS may briefly remain CHARGING after unplug.
                val plugged = (sticky?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0
                val previous = lastPlugged
                if (previous == null) {
                    lastPlugged = plugged
                    if (plugged) show(if (level >= 0) "⚡ 正在充电 · ${level}%" else "⚡ 正在充电")
                    XposedBridge.log("StatusLab: initial plugged=$plugged source=$source")
                    return
                }
                if (plugged) {
                    lastPlugged = true
                    disconnectToken++
                    show(if (level >= 0) "⚡ 正在充电 · ${level}%" else "⚡ 正在充电")
                } else if (previous) {
                    lastPlugged = false
                    showDisconnected()
                }
            }

            val receiver = object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) {
                    XposedBridge.log("StatusLab: received ${intent.action}")
                    samplePowerState(intent.action ?: "broadcast")
                }
            }
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_BATTERY_CHANGED)
                addAction(Intent.ACTION_POWER_CONNECTED)
                addAction(Intent.ACTION_POWER_DISCONNECTED)
            }
            if (android.os.Build.VERSION.SDK_INT >= 33) {
                app.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
            } else {
                @Suppress("DEPRECATION")
                app.registerReceiver(receiver, filter)
            }

            samplePowerState("initial")
            val handler = Handler(Looper.getMainLooper())
            val poll = object : Runnable {
                override fun run() {
                    try {
                        samplePowerState("poll")
                    } catch (t: Throwable) {
                        XposedBridge.log("StatusLab: power poll failed: ${t.message}")
                    }
                    handler.postDelayed(this, POLL_INTERVAL_MS)
                }
            }
            handler.postDelayed(poll, POLL_INTERVAL_MS)
            XposedBridge.log("StatusLab: capsule installed; 500ms battery polling enabled.")
        } catch (t: Throwable) {
            installed = false
            XposedBridge.log("StatusLab: charging capsule install failed: ${t.stackTraceToString()}")
        }
    }

    private fun dp(context: Context, value: Int): Int =
        (value * context.resources.displayMetrics.density).toInt()
}
