package com.statuslab.living

import android.app.Application
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.BatteryManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import de.robv.android.xposed.XposedBridge
import java.lang.reflect.Method
import java.util.Collections
import java.util.WeakHashMap

/** Experimental passive capsule layer inside Xiaomi's native Dynamic Island window. */
internal object NativeCapsuleTakeover {
    private const val CREATOR_CLASS = "miui.systemui.dynamicisland.window.DynamicIslandWindowViewCreator"
    private const val TAG = "StatusLab.NativeCapsule"
    private const val POLL_MS = 500L

    @Volatile private var app: Application? = null
    @Volatile private var discoveryInstalled = false
    @Volatile private var creatorHooked = false
    private val pills = Collections.newSetFromMap(
        Collections.synchronizedMap(WeakHashMap<TextView, Boolean>())
    )
    private val handler = Handler(Looper.getMainLooper())
    private var lastPlugged: Boolean? = null
    private var disconnectedUntil = 0L
    private var polling = false

    fun initialize(application: Application) {
        app = application
        startPolling()
    }

    fun watchPluginClassLoader() {
        if (discoveryInstalled) return
        discoveryInstalled = true
        try {
            XposedBridge.hookAllMethods(
                ClassLoader::class.java, "loadClass",
                object : de.robv.android.xposed.XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        if (param.args.firstOrNull() != CREATOR_CLASS) return
                        val clazz = param.result as? Class<*> ?: return
                        hookCreator(clazz)
                    }
                }
            )
            XposedBridge.log("StatusLab: watching plugin class loader for native island creator.")
        } catch (t: Throwable) {
            XposedBridge.log("StatusLab: class-loader hook failed: ${t.stackTraceToString()}")
        }
    }

    @Synchronized
    private fun hookCreator(clazz: Class<*>) {
        if (creatorHooked) return
        try {
            val method: Method = clazz.getDeclaredMethod("createView").apply { isAccessible = true }
            XposedBridge.hookMethod(method, object : de.robv.android.xposed.XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    try {
                        val getWindowView = clazz.getDeclaredMethod("getWindowView").apply { isAccessible = true }
                        val root = getWindowView.invoke(param.thisObject) as? ViewGroup ?: return
                        root.post { attachCapsule(root) }
                    } catch (t: Throwable) {
                        XposedBridge.log("StatusLab: native window lookup failed: ${t.stackTraceToString()}")
                    }
                }
            })
            creatorHooked = true
            XposedBridge.log("StatusLab: hooked DynamicIslandWindowViewCreator.createView().")
        } catch (t: Throwable) {
            XposedBridge.log("StatusLab: creator hook failed: ${t.stackTraceToString()}")
        }
    }

    private fun attachCapsule(root: ViewGroup) {
        val context = app ?: return
        try {
            for (i in 0 until root.childCount) if (root.getChildAt(i).tag == TAG) return
            val pill = TextView(context).apply {
                tag = TAG
                textSize = 12f
                setTextColor(Color.WHITE)
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                gravity = Gravity.CENTER
                setPadding(dp(context, 15), dp(context, 7), dp(context, 15), dp(context, 7))
                background = GradientDrawable().apply {
                    setColor(Color.argb(226, 19, 26, 39))
                    cornerRadius = dp(context, 24).toFloat()
                    setStroke(dp(context, 1), Color.argb(145, 190, 225, 255))
                }
                isClickable = false
                isFocusable = false
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                visibility = View.GONE
                elevation = dp(context, 8).toFloat()
            }
            val lp = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP or Gravity.CENTER_HORIZONTAL
            ).apply { topMargin = dp(context, 2) }
            root.addView(pill, lp)
            synchronized(pills) { pills.add(pill) }
            updatePills()
            XposedBridge.log("StatusLab: passive capsule attached inside native DynamicIslandWindowView.")
        } catch (t: Throwable) {
            XposedBridge.log("StatusLab: native capsule attach failed: ${t.stackTraceToString()}")
        }
    }

    private fun startPolling() {
        if (polling) return
        polling = true
        val task = object : Runnable {
            override fun run() {
                try {
                    sampleBattery()
                    updatePills()
                } catch (t: Throwable) {
                    XposedBridge.log("StatusLab: native capsule polling failed: ${t.message}")
                }
                handler.postDelayed(this, POLL_MS)
            }
        }
        handler.post(task)
    }

    private fun stickyBattery() = app?.registerReceiver(
        null, android.content.IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED)
    )

    private fun sampleBattery() {
        val plugged = (stickyBattery()?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0
        val previous = lastPlugged
        if (previous == null) lastPlugged = plugged
        else if (previous && !plugged) {
            disconnectedUntil = SystemClock.uptimeMillis() + 1800L
            lastPlugged = false
        } else if (!previous && plugged) {
            disconnectedUntil = 0L
            lastPlugged = true
        }
    }

    private fun updatePills() {
        val sticky = stickyBattery()
        val plugged = (sticky?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0
        val level = sticky?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val disconnected = SystemClock.uptimeMillis() < disconnectedUntil
        synchronized(pills) {
            val iterator = pills.iterator()
            while (iterator.hasNext()) {
                val pill = iterator.next()
                // The plugin creator returns before WindowManager attaches the native
                // root. Keep the pill registered until that first attachment occurs.
                if (!pill.isAttachedToWindow) continue
                when {
                    plugged -> {
                        pill.text = if (level >= 0) "⚡ 正在充电 · ${level}%" else "⚡ 正在充电"
                        pill.visibility = View.VISIBLE
                        pill.alpha = 1f
                    }
                    disconnected -> {
                        pill.text = "↗ 已断开充电"
                        pill.visibility = View.VISIBLE
                        pill.alpha = 1f
                    }
                    else -> pill.visibility = View.GONE
                }
            }
        }
    }

    private fun dp(context: Context, value: Int) =
        (value * context.resources.displayMetrics.density).toInt()
}
