package org.example.snake

import kotlin.random.Random

data class Cell(val x: Int, val y: Int)

enum class Dir(val dx: Int, val dy: Int) {
    UP(0, -1), DOWN(0, 1), LEFT(-1, 0), RIGHT(1, 0);

    fun isOpposite(other: Dir) = dx + other.dx == 0 && dy + other.dy == 0
}

enum class Status { READY, RUNNING, PAUSED, OVER }

class SnakeGame(
    width: Int = 24,
    height: Int = 16,
    private val random: Random = Random.Default,
) {
    var width = width; private set
    var height = height; private set
    var snake: List<Cell> = emptyList(); private set
    var food: Cell = Cell(0, 0); private set
    var dir: Dir = Dir.RIGHT; private set
    var status: Status = Status.READY; private set
    var score: Int = 0; private set
    var highScore: Int = 0; private set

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

    val tickMillis: Long get() = (140 - score * 2).coerceAtLeast(60).toLong()

    fun tick() {
        if (status != Status.RUNNING) return
        pending.removeFirstOrNull()?.let { dir = it }

        val head = snake.first()
        val next = Cell(head.x + dir.dx, head.y + dir.dy)
        val grows = next == food
        val body = if (grows) snake else snake.dropLast(1)

        val hitWall = next.x !in 0 until width || next.y !in 0 until height
        if (hitWall || next in body) {
            status = Status.OVER
            highScore = maxOf(highScore, score)
            return
        }

        snake = listOf(next) + body
        if (grows) {
            score++
            if (snake.size == width * height) {
                status = Status.OVER
                highScore = maxOf(highScore, score)
            } else {
                food = spawnFood()
            }
        }
    }

    private fun spawnFood(): Cell {
        val taken = snake.toHashSet()
        val free = (0 until width * height)
            .map { Cell(it % width, it / width) }
            .filter { it !in taken }
        return free[random.nextInt(free.size)]
    }
}
