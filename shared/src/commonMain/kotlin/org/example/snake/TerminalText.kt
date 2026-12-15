package org.example.snake

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer

@Composable
fun TerminalText(
    text: AnnotatedString,
    style: TextStyle,
    modifier: Modifier = Modifier,
    fitCols: Int = 52,
    fitRows: Int = 28,
    center: Boolean = false,
) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current

    BoxWithConstraints(modifier.fillMaxSize()) {
        val baseCell = remember(style) { measurer.measure("0", style).size }
        val baseLine = with(density) { style.lineHeight.toPx() }
        val scale = minOf(
            constraints.maxWidth / (fitCols * baseCell.width.toFloat()),
            constraints.maxHeight / (fitRows * baseLine),
            2f,
        )
        val scaled = remember(style, scale) {
            style.copy(
                fontSize = style.fontSize * scale,
                lineHeight = style.lineHeight * scale,
                shadow = style.shadow?.let { it.copy(blurRadius = it.blurRadius * scale) },
            )
        }
        val glyphs = remember(scaled) { HashMap<Pair<Char, Color>, TextLayoutResult>() }
        val cellW = baseCell.width * scale
        val cellH = baseLine * scale

        val colors = Array(text.length) { style.color }
        for (span in text.spanStyles) {
            val c = span.item.color
            if (c != Color.Unspecified) for (i in span.start until span.end) colors[i] = c
        }
        val lines = text.text.split('\n')
        val cols = lines.maxOf { it.length }

        val width = with(density) { (cols * cellW).toDp() }
        val height = with(density) { (lines.size * cellH).toDp() }

        Canvas(Modifier.align(if (center) Alignment.Center else Alignment.TopStart).size(width, height)) {
            var index = 0
            lines.forEachIndexed { row, line ->
                line.forEachIndexed { col, ch ->
                    val color = colors[index + col]
                    val topLeft = Offset(col * cellW, row * cellH)
                    when (ch) {
                        ' ' -> Unit
                        '█' -> drawRect(color, topLeft, Size(cellW, cellH))
                        else -> {
                            val glyph = glyphs.getOrPut(ch to color) {
                                measurer.measure(ch.toString(), scaled.copy(color = color))
                            }
                            val x = topLeft.x + (cellW - glyph.size.width) / 2
                            val y = topLeft.y + (cellH - glyph.size.height) / 2
                            drawText(glyph, topLeft = Offset(x, y))
                        }
                    }
                }
                index += line.length + 1
            }
        }
    }
}
