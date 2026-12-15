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
        eaten = 30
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

class GoldenTest {
    @Test
    fun eatingGoldenGivesBonusAndGrows() {
        val g = SnakeGame(30, 9, Random(5), goldenChance = Int.MAX_VALUE)
        g.togglePause()
        val head = g.snake.first()
        g.placeGolden(Cell(head.x + 1, head.y))
        val size = g.snake.size
        g.tick()
        assertEquals(SnakeGame.GOLDEN_POINTS, g.score)
        assertEquals(0, g.eaten)
        assertEquals(size + 1, g.snake.size)
        assertEquals(null, g.golden)
        assertTrue(g.bonusFlash > 0)
    }

    @Test
    fun goldenDisappearsAfterTime() {
        val g = SnakeGame(200, 5, Random(5), goldenChance = Int.MAX_VALUE)
        g.togglePause()
        g.placeGolden(Cell(0, 0))
        var t = 0L
        while (t < SnakeGame.GOLDEN_MS - SnakeGame.GOLDEN_BLINK_MS - 200) { t += g.tickMillis; g.tick() }
        assertTrue(g.golden != null && !g.goldenBlinking)
        while (t < SnakeGame.GOLDEN_MS - 200) { t += g.tickMillis; g.tick() }
        assertTrue(g.goldenBlinking)
        while (t < SnakeGame.GOLDEN_MS + 200) { t += g.tickMillis; g.tick() }
        assertEquals(null, g.golden)
    }

    @Test
    fun goldenNeedsSomeFoodFirst() {
        val g = SnakeGame(200, 5, Random(5), goldenChance = 1)
        g.togglePause()
        repeat(20) { g.tick() }
        assertEquals(null, g.golden)
        g.eaten = SnakeGame.GOLDEN_MIN_EATEN
        g.tick()
        assertTrue(g.golden != null)
    }
}

class ModeTest {
    @Test
    fun noWallWrapsAround() {
        val g = SnakeGame(10, 10, Random(1))
        g.reset(mode = Mode.NO_WALL)
        g.togglePause()
        repeat(6) { g.tick() }
        assertEquals(Status.RUNNING, g.status)
        assertEquals(0, g.snake.first().x)
    }

    @Test
    fun mazeWallsEndGameAndBlockFood() {
        val g = SnakeGame(24, 16, Random(1))
        g.reset(mode = Mode.MAZE)
        assertTrue(g.walls.isNotEmpty())
        assertTrue(g.food !in g.walls)
        assertTrue(g.snake.none { it in g.walls })
        g.togglePause()
        repeat(2) { g.tick() }
        g.turn(Dir.UP)
        repeat(3) { g.tick() }
        assertEquals(Status.RUNNING, g.status)
        g.tick()
        assertEquals(Status.OVER, g.status)
    }

    @Test
    fun speedModeStartsFast() {
        val g = SnakeGame(10, 10, Random(1))
        g.reset(mode = Mode.SPEED)
        assertTrue(g.speed > SnakeGame.RAGE_MIN_SPEED)
        g.reset(mode = Mode.CLASSIC)
        assertEquals(1, g.speed)
    }

    @Test
    fun highScoreIsPerMode() {
        val g = SnakeGame(10, 10, Random(1))
        g.reset(mode = Mode.MAZE)
        assertEquals(0, g.highScore)
        assertTrue(g.walls.isNotEmpty())
        g.reset(mode = Mode.CLASSIC)
        assertTrue(g.walls.isEmpty())
    }
}
