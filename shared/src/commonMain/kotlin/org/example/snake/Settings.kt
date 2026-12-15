package org.example.snake

expect fun loadSetting(key: String): String?

expect fun saveSetting(key: String, value: String?)
