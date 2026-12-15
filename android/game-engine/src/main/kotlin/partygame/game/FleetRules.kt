package partygame.game

import kotlin.random.Random

object FleetRules {
    val lengths = listOf(4,3,3,2,2,2,1,1,1,1)
    fun neighbors(cell: Int): Set<Int> = (-1..1).flatMap { dy ->
        (-1..1).mapNotNull { dx ->
            val x = cell % 10 + dx
            val y = cell / 10 + dy
            if (x in 0..9 && y in 0..9) y * 10 + x else null
        }
    }.toSet()

    fun placement(start: Int, length: Int, vertical: Boolean): List<Int>? {
        if (start !in 0..99 || length !in 1..4) return null
        if (vertical && start / 10 + length > 10 || !vertical && start % 10 + length > 10) return null
        return List(length) { start + it * if (vertical) 10 else 1 }
    }

    fun valid(fleet: List<List<Int>>, complete: Boolean = true): Boolean {
        if (fleet.size > lengths.size || complete && fleet.map { it.size }.sorted() != lengths.sorted()) return false
        if (!complete && fleet.groupingBy { it.size }.eachCount().any { (size,count) -> count > lengths.count { it == size } }) return false
        val occupied = mutableSetOf<Int>()
        for (ship in fleet) {
            if (ship.isEmpty() || ship.any { it !in 0..99 }) return false
            val sorted = ship.sorted()
            if (placement(sorted.first(), sorted.size, false) != sorted && placement(sorted.first(), sorted.size, true) != sorted) return false
            if (ship.any { neighbors(it).any(occupied::contains) }) return false
            occupied.addAll(ship)
        }
        return true
    }

    fun randomFleet(random: Random): List<List<Int>> {
        val ships = mutableListOf<List<Int>>()
        fun place(index: Int): Boolean {
            if (index == lengths.size) return true
            val candidates = (0..99).flatMap { start ->
                listOfNotNull(placement(start,lengths[index],false),placement(start,lengths[index],true))
            }.distinct().shuffled(random)
            for (candidate in candidates) {
                if (!valid(ships + listOf(candidate), false)) continue
                ships.add(candidate)
                if (place(index + 1)) return true
                ships.removeAt(ships.lastIndex)
            }
            return false
        }
        check(place(0))
        return ships.toList()
    }

    fun marks(fleet: List<List<Int>>, shots: Set<Int>, own: Boolean): List<String> {
        val sunk = fleet.filter { ship -> ship.all(shots::contains) }.flatten().toSet()
        val occupied = fleet.flatten().toSet()
        val blocked = sunk.flatMap(::neighbors).toSet() - occupied
        return (0..99).map { cell -> when {
            cell in sunk -> "sunk"
            cell in shots && cell in occupied -> "hit"
            cell in shots -> "miss"
            cell in blocked -> "clear"
            own && cell in occupied -> "ship"
            else -> "unknown"
        } }
    }

    fun target(marks: List<String>, difficulty: Int, random: Random): Int {
        val available = marks.indices.filter { marks[it] == "unknown" }
        require(available.isNotEmpty())
        if (difficulty == 0) return available.random(random)
        val hits = marks.indices.filter { marks[it] == "hit" }
        val adjacent = available.filter { cell -> hits.any { kotlin.math.abs(cell%10-it%10)+kotlin.math.abs(cell/10-it/10)==1 } }
        if (adjacent.isNotEmpty()) {
            if (difficulty == 2) {
                val aligned = adjacent.filter { cell ->
                    hits.any { a -> hits.any { b -> a != b &&
                        ((a/10 == b/10 && cell/10 == a/10 && kotlin.math.abs(a%10-b%10)==1) ||
                         (a%10 == b%10 && cell%10 == a%10 && kotlin.math.abs(a/10-b/10)==1))
                    } }
                }
                if (aligned.isNotEmpty()) return aligned.random(random)
            }
            return adjacent.random(random)
        }
        val parity = available.filter { (it%10+it/10)%2==0 }
        return if (difficulty==2 && parity.isNotEmpty()) parity.random(random) else available.random(random)
    }
}
