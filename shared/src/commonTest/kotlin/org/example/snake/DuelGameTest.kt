package org.example.snake

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DuelGameTest {
    @Test
    fun bothMoveEachTick() {
        val g = DuelGame(random = Random(1))
        val h = g.host.first()
        val q = g.guest.first()
        g.tick()
        assertEquals(Cell(h.x + 1, h.y), g.host.first())
        assertEquals(Cell(q.x - 1, q.y), g.guest.first())
        assertEquals(Outcome.NONE, g.outcome)
    }

    @Test
    fun hittingWallLoses() {
        val g = DuelGame(random = Random(1))
        g.turn(Side.HOST, Dir.UP)
        repeat(10) { g.tick() }
        assertEquals(Outcome.GUEST, g.outcome)
    }

    @Test
    fun runningIntoOpponentLoses() {
        val g = DuelGame(random = Random(1))
        g.turn(Side.GUEST, Dir.UP)
        var guard = 0
        while (!g.over && guard++ < 40) {
            if (g.guest.first().y == g.host.first().y + 1) g.turn(Side.GUEST, Dir.LEFT)
            g.tick()
        }
        assertTrue(g.over)
    }

    @Test
    fun snapshotRoundTrip() {
        val a = DuelGame(random = Random(2))
        repeat(3) { a.tick() }
        val b = DuelGame(random = Random(9))
        b.load(a.snapshot())
        assertEquals(a.host, b.host)
        assertEquals(a.guest, b.guest)
        assertEquals(a.food, b.food)
        assertEquals(a.tickCount, b.tickCount)
    }

    @Test
    fun sameSeedGivesSameFirstFood() {
        val a = SnakeGame(18, 16, Random(1), foodRandom = Random(42))
        val b = SnakeGame(18, 16, Random(7), foodRandom = Random(42))
        assertEquals(a.food, b.food)
    }
}
