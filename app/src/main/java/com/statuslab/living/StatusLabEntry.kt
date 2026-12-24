package com.statuslab.living

import android.app.Application
import android.content.Context
import de.robv.android.xposed.IXposedHookLoadPackage
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import de.robv.android.xposed.callbacks.XC_LoadPackage
import de.robv.android.xposed.XC_MethodHook

/**
 * HyperOS entry point. The native Dynamic Island classes are loaded by the
 * MIUI SystemUI plugin class loader, so locate the creator when that class loads.
 */
class StatusLabEntry : IXposedHookLoadPackage {
    override fun handleLoadPackage(lpparam: XC_LoadPackage.LoadPackageParam) {
        if (lpparam.packageName != "com.android.systemui") return

        XposedBridge.log("StatusLab: SystemUI detected; installing native-island discovery hook.")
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
                        NativeCapsuleTakeover.initialize(app)
                        NativeCapsuleTakeover.watchPluginClassLoader()
                    }
                }
            )
            XposedBridge.log("StatusLab: Application.attach hook installed.")
        } catch (t: Throwable) {
            XposedBridge.log("StatusLab: entry hook failed: ${t.stackTraceToString()}")
        }
    }
}
