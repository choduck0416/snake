package org.example.snake

private fun storageGet(key: String): String? = js("{ try { return localStorage.getItem(key); } catch (e) { return null; } }")

private fun storageSet(key: String, value: String): Unit = js("{ try { localStorage.setItem(key, value); } catch (e) {} }")

private fun storageRemove(key: String): Unit = js("{ try { localStorage.removeItem(key); } catch (e) {} }")

actual fun loadSetting(key: String): String? = storageGet(key)

actual fun saveSetting(key: String, value: String?) {
    if (value == null) storageRemove(key) else storageSet(key, value)
}
