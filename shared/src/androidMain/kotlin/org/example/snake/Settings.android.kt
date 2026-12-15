package org.example.snake

import android.content.Context
import android.content.SharedPreferences

private var prefs: SharedPreferences? = null

fun initSettings(context: Context) {
    prefs = context.getSharedPreferences("snake", Context.MODE_PRIVATE)
}

actual fun loadSetting(key: String): String? = prefs?.getString(key, null)

actual fun saveSetting(key: String, value: String?) {
    prefs?.edit()?.apply {
        if (value == null) remove(key) else putString(key, value)
        apply()
    }
}
