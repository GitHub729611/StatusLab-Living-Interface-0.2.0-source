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
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import de.robv.android.xposed.XposedBridge

/** Read-only SystemUI experiment: keep the charging capsule visible while external power is connected. */
internal object ChargingCapsule {
    // Hidden Android window type; not exposed in the public SDK constants.
    private const val STATUS_BAR_SUB_PANEL_TYPE = 2017
    @Volatile private var installed = false
    private var pill: TextView? = null
    private var disconnectToken = 0

    fun install(context: Context) {
        if (installed) return
        installed = true
        try {
            val app = context.applicationContext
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
                target.text = text
                if (target.visibility != View.VISIBLE) {
                    target.visibility = View.VISIBLE
                    target.animate().cancel()
                    target.alpha = 0f
                    target.scaleX = 0.92f
                    target.scaleY = 0.92f
                    target.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(220).start()
                }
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

            var lastConnected = false

            fun showDisconnected() {
                val token = ++disconnectToken
                lastConnected = false
                show("↗ 已断开充电")
                val target = pill ?: return
                target.postDelayed({
                    if (token == disconnectToken) hide()
                }, 1800L)
                XposedBridge.log("StatusLab: unplug transition detected.")
            }

            fun readBatteryState() {
                val sticky = app.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
                val level = sticky?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
                val status = sticky?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
                val plugged = (sticky?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0
                val connected = plugged || status == BatteryManager.BATTERY_STATUS_CHARGING ||
                    status == BatteryManager.BATTERY_STATUS_FULL
                lastConnected = connected
                if (connected && level >= 0) {
                    disconnectToken++
                    show(if (status == BatteryManager.BATTERY_STATUS_FULL) "✓ 电量已充满"
                        else "⚡ 正在充电 · ${level}%")
                }
            }

            val receiver = object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) {
                    when (intent.action) {
                        Intent.ACTION_POWER_CONNECTED -> {
                            disconnectToken++
                            readBatteryState()
                            val sticky = app.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
                            val level = sticky?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
                            lastConnected = true
                            if (level >= 0) show("⚡ 正在充电 · ${level}%") else show("⚡ 正在充电")
                        }
                        Intent.ACTION_POWER_DISCONNECTED -> showDisconnected()
                        Intent.ACTION_BATTERY_CHANGED -> {
                            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                            val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
                            val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
                            val connected = plugged || status == BatteryManager.BATTERY_STATUS_CHARGING ||
                                status == BatteryManager.BATTERY_STATUS_FULL
                            if (connected && level >= 0) {
                                lastConnected = true
                                disconnectToken++
                                show(if (status == BatteryManager.BATTERY_STATUS_FULL) "✓ 电量已充满"
                                    else "⚡ 正在充电 · ${level}%")
                            } else if (lastConnected && !connected) {
                                // Battery state transition is the primary unplug signal; do not rely
                                // solely on ACTION_POWER_DISCONNECTED being delivered by the ROM.
                                showDisconnected()
                            }
                        }
                    }
                }
            }

            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_BATTERY_CHANGED)
                addAction(Intent.ACTION_POWER_CONNECTED)
                addAction(Intent.ACTION_POWER_DISCONNECTED)
            }
            if (android.os.Build.VERSION.SDK_INT >= 33) {
                app.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                @Suppress("DEPRECATION")
                app.registerReceiver(receiver, filter)
            }
            readBatteryState()
            XposedBridge.log("StatusLab: persistent charging capsule installed.")
        } catch (t: Throwable) {
            installed = false
            XposedBridge.log("StatusLab: charging capsule install failed: ${t.stackTraceToString()}")
        }
    }

    private fun dp(context: Context, value: Int): Int =
        (value * context.resources.displayMetrics.density).toInt()
}
