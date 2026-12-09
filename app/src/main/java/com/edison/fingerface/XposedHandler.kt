package com.edison.fingerface

import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.hardware.fingerprint.MyFingerprintManager
import android.util.Log
import android.view.View
import android.widget.Button
import android.widget.TextView
import io.github.libxposed.api.XposedInterface.ExceptionMode
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface.ModuleLoadedParam
import io.github.libxposed.api.XposedModuleInterface.PackageReadyParam

class XposedHandler : XposedModule() {

    private var remotePrefs: SharedPreferences? = null

    override fun onModuleLoaded(param: ModuleLoadedParam) {
        if (param.isSystemServer || param.processName in IGNORED_PACKAGES) {
            detach()
            return
        }
        remotePrefs = runCatching { getRemotePreferences(PREF_NAME) }.getOrNull()
    }

    override fun onPackageReady(param: PackageReadyParam) {
        when (param.packageName) {
            in IGNORED_PACKAGES -> return
            SYSTEMUI_PACKAGE -> hookSystemUiBiometric(param.classLoader)
            else -> {
                val cl = param.classLoader
                hookFingerprintService(cl)
                hookPackageManager(cl)
            }
        }
    }

    private fun getBoolPref(key: String, defaultValue: Boolean = true): Boolean {
        return runCatching {
            remotePrefs?.getBoolean(key, defaultValue) ?: defaultValue
        }.getOrDefault(defaultValue)
    }

    private fun isConfirmationRequired(): Boolean = getBoolPref(MainActivity.REQUIRE_CONFIRM, true)
    private fun isHideConfirmIconEnabled(): Boolean = getBoolPref(MainActivity.HIDE_CONFIRM_ICON, true)
    private fun isRenameConfirmBtnEnabled(): Boolean = getBoolPref(MainActivity.RENAME_CONFIRM_BTN, true)

    private fun hookFingerprintService(cl: ClassLoader) {
        runCatching {
            val contextImplClass = Class.forName("android.app.ContextImpl", false, cl)
            val getSystemService = contextImplClass.getDeclaredMethod("getSystemService", String::class.java)
            hook(getSystemService)
                .setExceptionMode(ExceptionMode.PROTECTIVE)
                .intercept { chain ->
                    if (chain.getArg(0)?.toString() == "fingerprint") {
                        MyFingerprintManager(chain.thisObject as Context) { isConfirmationRequired() }
                    } else {
                        chain.proceed()
                    }
                }
        }.onFailure {
            log(Log.ERROR, TAG, "Failed to hook ContextImpl.getSystemService", it)
        }
    }

    private fun hookPackageManager(cl: ClassLoader) {
        runCatching {
            val pmClass = Class.forName("android.app.ApplicationPackageManager", false, cl)

            val hasSystemFeature = pmClass.getDeclaredMethod("hasSystemFeature", String::class.java)
            hook(hasSystemFeature)
                .setExceptionMode(ExceptionMode.PROTECTIVE)
                .intercept { chain ->
                    if (chain.getArg(0)?.toString() == PackageManager.FEATURE_FINGERPRINT) {
                        true
                    } else {
                        chain.proceed()
                    }
                }

            val hasSystemFeatureVersioned = pmClass.getDeclaredMethod(
                "hasSystemFeature",
                String::class.java,
                Int::class.javaPrimitiveType
            )
            hook(hasSystemFeatureVersioned)
                .setExceptionMode(ExceptionMode.PROTECTIVE)
                .intercept { chain ->
                    if (chain.getArg(0)?.toString() == PackageManager.FEATURE_FINGERPRINT) {
                        true
                    } else {
                        chain.proceed()
                    }
                }
        }.onFailure {
            log(Log.ERROR, TAG, "Failed to hook ApplicationPackageManager.hasSystemFeature", it)
        }
    }

    private fun hookSystemUiBiometric(cl: ClassLoader) {
        hookOplusAuthBiometricView(cl)
        hookBiometricViewBinder(cl)
    }

    private fun hookOplusAuthBiometricView(cl: ClassLoader) {
        runCatching {
            val baseViewClass = Class.forName("com.oplus.systemui.biometrics.OplusAuthBiometricView", false, cl)
            val faceAndFpClass = Class.forName(
                "com.oplus.systemui.biometrics.OplusAuthBiometricFingerprintAndFaceView",
                false,
                cl
            )
            val confirmBtnField = baseViewClass.getDeclaredField("mConfirmButton").apply { isAccessible = true }
            val iconViewField = baseViewClass.getDeclaredField("mIconView").apply { isAccessible = true }

            val applyUiFix = { target: Any ->
                if (isRenameConfirmBtnEnabled()) {
                    (confirmBtnField.get(target) as? TextView)?.apply {
                        text = CONFIRM_PAY_TEXT
                    }
                }
                if (isHideConfirmIconEnabled()) {
                    (iconViewField.get(target) as? View)?.apply {
                        alpha = 0f
                        visibility = View.INVISIBLE
                    }
                }
            }

            val updateStateSub = faceAndFpClass.getDeclaredMethod("updateState", Int::class.javaPrimitiveType)
            hook(updateStateSub)
                .setExceptionMode(ExceptionMode.PROTECTIVE)
                .intercept { chain ->
                    val result = chain.proceed()
                    val state = chain.getArg(0) as? Int
                    if (state == STATE_PENDING_CONFIRMATION) {
                        chain.thisObject?.let(applyUiFix)
                    }
                    result
                }

            val updateStateBase = baseViewClass.getDeclaredMethod("updateState", Int::class.javaPrimitiveType)
            hook(updateStateBase)
                .setExceptionMode(ExceptionMode.PROTECTIVE)
                .intercept { chain ->
                    val result = chain.proceed()
                    val state = chain.getArg(0) as? Int
                    val target = chain.thisObject
                    if (state == STATE_PENDING_CONFIRMATION && target != null) {
                        val confirmBtn = confirmBtnField.get(target) as? TextView
                        if (confirmBtn?.visibility == View.VISIBLE) {
                            applyUiFix(target)
                        }
                    }
                    result
                }
        }.onFailure {
            log(Log.ERROR, TAG, "Failed to hook OplusAuthBiometricView", it)
        }
    }

    private fun hookBiometricViewBinder(cl: ClassLoader) {
        runCatching {
            val binderClass = Class.forName(
                "com.android.systemui.biometrics.ui.binder.BiometricViewBinder",
                false,
                cl
            )
            val bindMethod = binderClass.declaredMethods.firstOrNull {
                it.name == "bind" && it.parameterCount > 0 && View::class.java.isAssignableFrom(it.parameterTypes[0])
            } ?: return

            hook(bindMethod)
                .setExceptionMode(ExceptionMode.PROTECTIVE)
                .intercept { chain ->
                    val result = chain.proceed()
                    val rootView = chain.getArg(0) as? View ?: return@intercept result
                    val res = rootView.resources
                    val confirmId = res.getIdentifier("button_confirm", "id", SYSTEMUI_PACKAGE)
                        .takeIf { it != 0 } ?: 0x7f0a0285
                    val iconId = res.getIdentifier("biometric_icon", "id", SYSTEMUI_PACKAGE)
                        .takeIf { it != 0 } ?: 0x7f0a01d7

                    val titleId = res.getIdentifier("title", "id", SYSTEMUI_PACKAGE)
                        .takeIf { it != 0 } ?: 0x7f0a0f37
                    val titleView = rootView.findViewById<TextView>(titleId)
                    val confirmBtn = rootView.findViewById<Button>(confirmId)
                    val iconView = rootView.findViewById<View>(iconId)

                    val syncUi = {
                        if (titleView != null) {
                            val titleStr = titleView.text?.toString() ?: ""
                            if (titleStr.isBlank() || titleStr == "Fingerface") {
                                if (titleView.visibility != View.GONE) {
                                    titleView.visibility = View.GONE
                                }
                            }
                        }
                        if (confirmBtn != null && confirmBtn.visibility == View.VISIBLE) {
                            if (isRenameConfirmBtnEnabled() && confirmBtn.text?.toString() != CONFIRM_PAY_TEXT) {
                                confirmBtn.text = CONFIRM_PAY_TEXT
                            }
                            if (isHideConfirmIconEnabled() && iconView != null) {
                                if (iconView.alpha != 0f) {
                                    iconView.alpha = 0f
                                }
                                if (iconView.visibility != View.INVISIBLE) {
                                    iconView.visibility = View.INVISIBLE
                                }
                            }
                        }
                    }
                    titleView?.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> syncUi() }
                    confirmBtn?.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> syncUi() }
                    iconView?.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> syncUi() }
                    syncUi()
                    result
                }
        }.onFailure {
            log(Log.ERROR, TAG, "Failed to hook BiometricViewBinder", it)
        }
    }

    companion object {
        private const val TAG = "Fingerface"
        const val PREF_NAME = "xposed_prefs"
        private const val SYSTEMUI_PACKAGE = "com.android.systemui"
        private const val STATE_PENDING_CONFIRMATION = 5
        private const val CONFIRM_PAY_TEXT = "确认支付"
        private val IGNORED_PACKAGES = setOf(
            "android",
            "com.android.settings"
        )
    }
}
