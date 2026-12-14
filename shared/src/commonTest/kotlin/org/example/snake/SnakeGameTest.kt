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

class RageTest {
    private fun fastGame(chance: Int) = SnakeGame(200, 5, Random(3), rageChance = chance).apply {
        score = 30
        togglePause()
    }

    private fun SnakeGame.runFor(millis: Long) {
        var t = 0L
        while (t < millis && status == Status.RUNNING) {
            t += tickMillis
            tick()
        }
    }

    @Test
    fun noRageAtLowSpeed() {
        val g = SnakeGame(200, 5, Random(3), rageChance = 1)
        g.togglePause()
        repeat(50) { g.tick() }
        assertEquals(Rage.NONE, g.rage)
    }

    @Test
    fun warningThenFasterThenBack() {
        val g = fastGame(chance = 1)
        val normal = g.tickMillis
        g.tick()
        assertEquals(Rage.WARNING, g.rage)
        assertEquals(normal, g.tickMillis)

        g.runFor(SnakeGame.RAGE_WARNING_MS)
        assertEquals(Rage.ACTIVE, g.rage)
        assertTrue(g.tickMillis < normal)

        g.runFor(SnakeGame.RAGE_ACTIVE_MS)
        assertEquals(Rage.NONE, g.rage)
        assertEquals(Status.RUNNING, g.status)
    }

    @Test
    fun cooldownBetweenRages() {
        val g = fastGame(chance = 1)
        g.tick()
        g.runFor(SnakeGame.RAGE_WARNING_MS)
        g.runFor(SnakeGame.RAGE_ACTIVE_MS)
        assertEquals(Rage.NONE, g.rage)
        g.runFor(SnakeGame.RAGE_COOLDOWN_MS / 2)
        assertEquals(Rage.NONE, g.rage)
    }
}
