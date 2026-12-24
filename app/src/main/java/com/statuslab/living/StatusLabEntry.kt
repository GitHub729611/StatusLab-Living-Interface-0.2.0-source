package com.statuslab.living

import de.robv.android.xposed.IXposedHookLoadPackage
import de.robv.android.xposed.callbacks.XC_LoadPackage
import de.robv.android.xposed.XposedBridge

class StatusLabEntry : IXposedHookLoadPackage {
    override fun handleLoadPackage(lpparam: XC_LoadPackage.LoadPackageParam) {
        if (lpparam.packageName == "com.android.systemui") {
            XposedBridge.log("StatusLab: SystemUI process loaded; safe architecture build, no UI hooks installed.")
        }
    }
}
