package org.example.snake

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SnakeGameTest {
    private fun game() = SnakeGame(10, 10, Random(1))

    @Test
    fun movesRightOnStart() {
        val g = game()
        g.togglePause()
        val head = g.snake.first()
        g.tick()
        assertEquals(Cell(head.x + 1, head.y), g.snake.first())
        assertEquals(3, g.snake.size)
    }

    @Test
    fun cannotReverseIntoItself() {
        val g = game()
        val head = g.snake.first()
        g.turn(Dir.LEFT)
        g.tick()
        assertEquals(Status.RUNNING, g.status)
        assertEquals(Cell(head.x + 1, head.y), g.snake.first())
    }

    @Test
    fun hittingWallEndsGame() {
        val g = game()
        g.togglePause()
        repeat(20) { g.tick() }
        assertEquals(Status.OVER, g.status)
    }

    @Test
    fun foodNeverOnSnake() {
        val g = game()
        assertTrue(g.food !in g.snake)
    }
}
