package com.statuslab.living

import android.content.Context
import android.content.res.Configuration
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import java.util.concurrent.atomic.AtomicInteger

/**
 * Moves only the native main-panel volume slider to the left column in portrait.
 *
 * The original controller, slider view, touch handling, callbacks, and adapter
 * lifecycle remain owned by MIUI. No RecyclerView or panel root is replaced.
 */
internal object NativePanelLayoutHook {
    private const val VOLUME_CONTROLLER =
        "miui.systemui.controlcenter.panel.main.volume.VolumeSliderController"

    @Volatile
    private var hookedLoader: ClassLoader? = null
    private val invocationCount = AtomicInteger(0)

    @Synchronized
    fun install(pluginLoader: ClassLoader, pluginContext: Context) {
        if (hookedLoader === pluginLoader) return

        try {
            XposedHelpers.findAndHookMethod(
                VOLUME_CONTROLLER,
                pluginLoader,
                "getRightOrLeft",
                object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        try {
                            val orientation = pluginContext.resources.configuration.orientation
                            val originalResult = param.result
                            val count = invocationCount.incrementAndGet()

                            // Log the first 20 calls so we can distinguish an uncalled
                            // method from an unexpected original value/orientation.
                            if (count <= 20) {
                                XposedBridge.log(
                                    "StatusLab NativePanel: getRightOrLeft call#$count original=$originalResult orientation=$orientation"
                                )
                            }

                            if (orientation != Configuration.ORIENTATION_PORTRAIT) return

                            if (originalResult == true) {
                                param.result = false
                                XposedBridge.log(
                                    "StatusLab NativePanel: native volume slider routed to left column (portrait)."
                                )
                            }
                        } catch (t: Throwable) {
                            XposedBridge.log(
                                "StatusLab NativePanel: volume placement check failed: ${t.javaClass.simpleName}: ${t.message}"
                            )
                        }
                    }
                }
            )
            hookedLoader = pluginLoader
            XposedBridge.log(
                "StatusLab NativePanel: targeted VolumeSliderController.getRightOrLeft hook installed."
            )
        } catch (t: Throwable) {
            XposedBridge.log(
                "StatusLab NativePanel: volume placement hook failed safely: ${t.javaClass.name}: ${t.message}"
            )
        }
    }
}
