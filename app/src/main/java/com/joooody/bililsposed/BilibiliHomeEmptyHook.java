package com.joooody.bililsposed;

import java.util.ArrayList;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

public final class BilibiliHomeEmptyHook implements IXposedHookLoadPackage {
    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) {
        if (!ModuleConstants.TARGET_PACKAGE.equals(lpparam.packageName)
                || !ModuleConstants.TARGET_PACKAGE.equals(lpparam.processName)) {
            return;
        }

        Class<?> callbackClass = XposedHelpers.findClassIfExists(
                ModuleConstants.HOME_CALLBACK_CLASS,
                lpparam.classLoader
        );
        Class<?> responseClass = XposedHelpers.findClassIfExists(
                ModuleConstants.FEED_RESPONSE_CLASS,
                lpparam.classLoader
        );
        if (callbackClass == null || responseClass == null) {
            XposedBridge.log(ModuleConstants.TAG + ": home callback classes missing");
            return;
        }

        if (XposedBridge.hookAllMethods(callbackClass, ModuleConstants.RESPONSE_CALLBACK_METHOD,
                new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        if (param.args.length == 0 || param.args[0] == null
                                || !ModuleConstants.FEED_RESPONSE_CLASS.equals(
                                param.args[0].getClass().getName())) {
                            return;
                        }
                        XposedHelpers.setObjectField(param.args[0], ModuleConstants.FEED_ITEMS_FIELD,
                                new ArrayList<>());
                    }
                }).isEmpty()) {
            XposedBridge.log(ModuleConstants.TAG + ": home response callback missing");
            return;
        }
        XposedBridge.log(ModuleConstants.TAG + ": home response hook installed");
    }
}
