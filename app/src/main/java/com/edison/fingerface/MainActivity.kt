package com.edison.fingerface

import android.app.Activity
import android.content.Context
import android.content.SharedPreferences
import android.os.Bundle
import android.view.View
import android.widget.Switch
import android.widget.TextView
import io.github.libxposed.service.XposedService
import io.github.libxposed.service.XposedServiceHelper

class MainActivity : Activity() {

    private var activePrefs: SharedPreferences? = null
    private lateinit var statusText: TextView
    private lateinit var confirmSwitch: Switch
    private lateinit var hideIconSwitch: Switch
    private lateinit var renameConfirmSwitch: Switch

    private val serviceListener = object : XposedServiceHelper.OnServiceListener {
        override fun onServiceBind(service: XposedService) {
            val remote = runCatching {
                service.getRemotePreferences(XposedHandler.PREF_NAME)
            }.getOrNull() ?: return

            runOnUiThread {
                activePrefs = remote
                statusText.setText(R.string.status_connected)
                syncSwitchesFromPrefs(remote)
            }
        }

        override fun onServiceDied(service: XposedService) {
            runOnUiThread {
                statusText.setText(R.string.status_disconnected)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        statusText = findViewById(R.id.status_text)
        confirmSwitch = findViewById(R.id.confirm_switch)
        hideIconSwitch = findViewById(R.id.hide_icon_switch)
        renameConfirmSwitch = findViewById(R.id.rename_confirm_switch)

        val fallbackPrefs = createDeviceProtectedStorageContext()
            .getSharedPreferences(XposedHandler.PREF_NAME, Context.MODE_PRIVATE)
        activePrefs = fallbackPrefs

        syncSwitchesFromPrefs(fallbackPrefs)
        bindRowClick(R.id.row_confirm, confirmSwitch)
        bindRowClick(R.id.row_hide_icon, hideIconSwitch)
        bindRowClick(R.id.row_rename_confirm, renameConfirmSwitch)

        XposedServiceHelper.registerListener(serviceListener)
    }

    private fun bindRowClick(rowId: Int, sw: Switch) {
        findViewById<View>(rowId).setOnClickListener {
            sw.toggle()
        }
    }

    private fun syncSwitchesFromPrefs(prefs: SharedPreferences) {
        bindSwitch(confirmSwitch, REQUIRE_CONFIRM, prefs.getBoolean(REQUIRE_CONFIRM, true))
        bindSwitch(hideIconSwitch, HIDE_CONFIRM_ICON, prefs.getBoolean(HIDE_CONFIRM_ICON, true))
        bindSwitch(renameConfirmSwitch, RENAME_CONFIRM_BTN, prefs.getBoolean(RENAME_CONFIRM_BTN, true))
    }

    private fun bindSwitch(sw: Switch, key: String, checked: Boolean) {
        sw.setOnCheckedChangeListener(null)
        sw.isChecked = checked
        sw.setOnCheckedChangeListener { _, isChecked ->
            activePrefs?.edit()?.putBoolean(key, isChecked)?.apply()
        }
    }

    companion object {
        const val REQUIRE_CONFIRM = "confirm"
        const val HIDE_CONFIRM_ICON = "hide_icon"
        const val RENAME_CONFIRM_BTN = "rename_confirm_btn"
    }
}
