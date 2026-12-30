package com.statuslab.living

import android.app.Application
import android.content.Context
import de.robv.android.xposed.IXposedHookLoadPackage
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import de.robv.android.xposed.callbacks.XC_LoadPackage
import de.robv.android.xposed.XC_MethodHook

/**
 * Stable HyperOS entry point.
 * Native Dynamic Island integration is intentionally disabled in this recovery release.
 */
class StatusLabEntry : IXposedHookLoadPackage {
    override fun handleLoadPackage(lpparam: XC_LoadPackage.LoadPackageParam) {
        if (lpparam.packageName != "com.android.systemui") return

        XposedBridge.log("StatusLab: SystemUI detected; installing safe charging capsule hook.")
        try {
            XposedHelpers.findAndHookMethod(
                Application::class.java,
                "attach",
                Context::class.java,
                object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        val app = param.thisObject as? Application ?: return
                        if (app.packageName != "com.android.systemui") return

                        XposedBridge.log("StatusLab: SystemUI Application.attach reached.")
                        // Recovery experiment: disable the TYPE_STATUS_BAR_SUB_PANEL overlay.
                        // This isolates whether the custom charging window is disturbing native status-bar layout.
                        XposedBridge.log("StatusLab: charging overlay disabled for native status-bar recovery test.")

                        try {
                            PluginLoaderProbe.inspect(app)
                            PluginLoaderProbe.install(app.classLoader)
                        } catch (t: Throwable) {
                            XposedBridge.log("StatusLab: plugin loader probe setup failed: ${t.stackTraceToString()}")
                        }
                    }
                }
            )
            XposedBridge.log("StatusLab: safe Application.attach hook installed.")
        } catch (t: Throwable) {
            XposedBridge.log("StatusLab: Application.attach hook failed: ${t.stackTraceToString()}")
        }
    }
}
