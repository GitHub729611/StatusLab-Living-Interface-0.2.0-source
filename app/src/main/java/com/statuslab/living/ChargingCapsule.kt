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

/** Read-only first SystemUI experiment: show battery charging state in a small capsule. */
internal object ChargingCapsule {
    // Hidden Android window type; not exposed in the public SDK constants.
    private const val STATUS_BAR_SUB_PANEL_TYPE = 2017
    @Volatile private var installed = false
    private var pill: TextView? = null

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

            val receiver = object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) {
                    if (intent.action != Intent.ACTION_BATTERY_CHANGED) return
                    val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                    val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
                    val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                        status == BatteryManager.BATTERY_STATUS_FULL
                    val target = pill ?: return
                    if (charging && level >= 0) {
                        target.text = if (status == BatteryManager.BATTERY_STATUS_FULL) "✓ 电量已充满"
                            else "⚡ 正在充电 · ${level}%"
                        if (target.visibility != View.VISIBLE) {
                            target.visibility = View.VISIBLE
                            target.animate().cancel()
                            target.alpha = 0f
                            target.scaleX = 0.92f
                            target.scaleY = 0.92f
                            target.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(220).start()
                        }
                    } else if (target.visibility == View.VISIBLE) {
                        target.animate().cancel()
                        target.animate().alpha(0f).setDuration(160).withEndAction {
                            target.visibility = View.GONE
                        }.start()
                    }
                }
            }
            val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
            if (android.os.Build.VERSION.SDK_INT >= 33) {
                app.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                @Suppress("DEPRECATION")
                app.registerReceiver(receiver, filter)
            }
            XposedBridge.log("StatusLab: charging capsule installed.")
        } catch (t: Throwable) {
            installed = false
            XposedBridge.log("StatusLab: charging capsule install failed: ${t.stackTraceToString()}")
        }
    }

    private fun dp(context: Context, value: Int): Int =
        (value * context.resources.displayMetrics.density).toInt()
}
