package org.example.snake

import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState

fun main() = application {
    Window(
        onCloseRequest = ::exitApplication,
        title = "C:\\GAMES\\SNAKE.EXE",
        state = rememberWindowState(
            width = 660.dp,
            height = 760.dp,
            position = WindowPosition.Aligned(androidx.compose.ui.Alignment.Center),
        ),
    ) {
        App()
    }
}
