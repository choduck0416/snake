package org.example.snake

import kotlin.random.Random

data class Cell(val x: Int, val y: Int)

enum class Dir(val dx: Int, val dy: Int) {
    UP(0, -1), DOWN(0, 1), LEFT(-1, 0), RIGHT(1, 0);

    fun isOpposite(other: Dir) = dx + other.dx == 0 && dy + other.dy == 0
}

enum class Status { READY, RUNNING, PAUSED, OVER }

enum class Rage { NONE, WARNING, ACTIVE }

class SnakeGame(
    width: Int = 24,
    height: Int = 16,
    private val random: Random = Random.Default,
    private val rageChance: Int = 100,
    private val goldenChance: Int = 90,
) {
    var width = width; private set
    var height = height; private set
    var snake: List<Cell> = emptyList(); private set
    var food: Cell = Cell(0, 0); private set
    var dir: Dir = Dir.RIGHT; private set
    var status: Status = Status.READY; private set
    var score: Int = 0; private set
    var eaten: Int = 0; internal set
    var golden: Cell? = null; private set
    var bonusFlash: Long = 0; private set
    var highScore: Int = 0; private set
    var rage: Rage = Rage.NONE; private set

    private var rageLeft = 0L
    private var goldenLeft = 0L
    private var rageCooldown = 0L

    private val pending = ArrayDeque<Dir>()

    init { reset() }

    fun reset(width: Int = this.width, height: Int = this.height) {
        this.width = width
        this.height = height
        val cy = height / 2
        snake = listOf(Cell(4, cy), Cell(3, cy), Cell(2, cy))
        dir = Dir.RIGHT
        pending.clear()
        score = 0
        eaten = 0
        golden = null
        goldenLeft = 0
        bonusFlash = 0
        rage = Rage.NONE
        rageLeft = 0
        rageCooldown = 0
        status = Status.READY
        food = spawnFood()
    }

    fun turn(d: Dir) {
        if (status == Status.OVER) return
        if (status == Status.READY) status = Status.RUNNING
        val last = pending.lastOrNull() ?: dir
        if (d == last || d.isOpposite(last)) return
        if (pending.size < 3) pending.addLast(d)
    }

    fun togglePause() {
        status = when (status) {
            Status.RUNNING -> Status.PAUSED
            Status.PAUSED, Status.READY -> Status.RUNNING
            Status.OVER -> Status.OVER
        }
    }

    private val baseTickMillis: Long get() = (140 - eaten * 2).coerceAtLeast(60).toLong()

    val speed: Int get() = ((140 - baseTickMillis) / 2 + 1).toInt()

    val tickMillis: Long get() = if (rage == Rage.ACTIVE) baseTickMillis * 3 / 5 else baseTickMillis

    val goldenBlinking: Boolean get() = golden != null && goldenLeft < GOLDEN_BLINK_MS

    fun tick() {
        if (status != Status.RUNNING) return
        val elapsed = tickMillis
        pending.removeFirstOrNull()?.let { dir = it }

        val head = snake.first()
        val next = Cell(head.x + dir.dx, head.y + dir.dy)
        val gotGolden = next == golden
        val grows = next == food || gotGolden
        val body = if (grows) snake else snake.dropLast(1)

        val hitWall = next.x !in 0 until width || next.y !in 0 until height
        if (hitWall || next in body) {
            status = Status.OVER
            highScore = maxOf(highScore, score)
            return
        }

        snake = listOf(next) + body
        if (gotGolden) {
            score += GOLDEN_POINTS
            golden = null
            bonusFlash = BONUS_FLASH_MS
        } else if (grows) {
            score++
            eaten++
        }
        if (snake.size == width * height) {
            status = Status.OVER
            highScore = maxOf(highScore, score)
            return
        }
        if (next == food) food = spawnFood()
        updateGolden(elapsed)
        updateRage(elapsed)
    }

    internal fun placeGolden(cell: Cell) {
        golden = cell
        goldenLeft = GOLDEN_MS
    }

    private fun updateGolden(elapsed: Long) {
        bonusFlash = (bonusFlash - elapsed).coerceAtLeast(0)
        val current = golden
        if (current != null) {
            goldenLeft -= elapsed
            if (goldenLeft <= 0) golden = null
        } else if (eaten >= GOLDEN_MIN_EATEN && random.nextInt(goldenChance) == 0) {
            val cell = freeCells(food).randomOrNull(random) ?: return
            placeGolden(cell)
        }
    }

    private fun updateRage(elapsed: Long) {
        rageLeft -= elapsed
        when (rage) {
            Rage.NONE -> {
                rageCooldown -= elapsed
                if (speed > RAGE_MIN_SPEED && rageCooldown <= 0 && random.nextInt(rageChance) == 0) {
                    rage = Rage.WARNING
                    rageLeft = RAGE_WARNING_MS
                }
            }
            Rage.WARNING -> if (rageLeft <= 0) {
                rage = Rage.ACTIVE
                rageLeft = RAGE_ACTIVE_MS
            }
            Rage.ACTIVE -> if (rageLeft <= 0) {
                rage = Rage.NONE
                rageCooldown = RAGE_COOLDOWN_MS
            }
        }
    }

    companion object {
        const val RAGE_MIN_SPEED = 25
        const val RAGE_WARNING_MS = 1000L
        const val RAGE_ACTIVE_MS = 2000L
        const val RAGE_COOLDOWN_MS = 6000L
        const val GOLDEN_POINTS = 5
        const val GOLDEN_MIN_EATEN = 3
        const val GOLDEN_MS = 5000L
        const val GOLDEN_BLINK_MS = 1500L
        const val BONUS_FLASH_MS = 1000L
    }

    private fun spawnFood(): Cell = freeCells(golden).random(random)

    private fun freeCells(also: Cell?): List<Cell> {
        val taken = snake.toHashSet()
        if (also != null) taken += also
        return (0 until width * height)
            .map { Cell(it % width, it / width) }
            .filter { it !in taken }
    }
}
