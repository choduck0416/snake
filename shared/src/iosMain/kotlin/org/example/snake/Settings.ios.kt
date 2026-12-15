package org.example.snake

import platform.Foundation.NSUserDefaults

actual fun loadSetting(key: String): String? = NSUserDefaults.standardUserDefaults.stringForKey(key)

actual fun saveSetting(key: String, value: String?) {
    val defaults = NSUserDefaults.standardUserDefaults
    if (value == null) defaults.removeObjectForKey(key) else defaults.setObject(value, key)
}
