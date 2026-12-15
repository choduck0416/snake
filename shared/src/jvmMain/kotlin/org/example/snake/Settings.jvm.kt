package org.example.snake

import java.util.prefs.Preferences

private val prefs by lazy { Preferences.userRoot().node("org/example/snake") }

actual fun loadSetting(key: String): String? = runCatching { prefs.get(key, null) }.getOrNull()

actual fun saveSetting(key: String, value: String?) {
    runCatching {
        if (value == null) prefs.remove(key) else prefs.put(key, value)
        prefs.flush()
    }
}
