package org.example.snake

interface Platform {
    val name: String
}

expect fun getPlatform(): Platform
