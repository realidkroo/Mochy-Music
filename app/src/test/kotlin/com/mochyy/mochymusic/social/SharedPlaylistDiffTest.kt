package com.mochyy.mochymusic.social

import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.random.Random

/** checks that the edits sent for a shared playlist always turn the server's copy into exactly what this phone shows */
class SharedPlaylistDiffTest {

    // the server's side, as the real one does it: removes, then adds and moves placed right after their entry (or first)
    private fun applyOps(server: MutableList<String>, ops: List<SharedOp>) {
        for (op in ops) {
            val at = when (val p = op.placement) {
                Placement.Start -> 0
                is Placement.After -> server.indexOf(p.entryId).let { if (it < 0) server.size else it + 1 }
                null -> server.size
            }
            when (op.kind) {
                SharedOp.Kind.Remove -> server.remove(op.entryId)
                SharedOp.Kind.Add -> if (op.entryId !in server) server.add(at, op.entryId)
                SharedOp.Kind.Move -> {
                    server.remove(op.entryId)
                    val again = when (val p = op.placement) {
                        is Placement.After -> server.indexOf(p.entryId) + 1
                        else -> 0
                    }
                    server.add(again, op.entryId)
                }
            }
        }
    }

    @Test
    fun `random local edits always end up on the server in the same order`() {
        val random = Random(42)
        repeat(500) { round ->
            val server = MutableList(random.nextInt(0, 30)) { "e$it" }
            val snapshot = SharedSnapshot(entries = server.toSet())
            // this phone's rows: the server's songs with their positions, then shuffled about, some deleted, some new
            val local = server.mapIndexed { i, id -> LocalRow(i, id, "%05d".format(i)) }.toMutableList()
            var next = 1000
            repeat(random.nextInt(0, 8)) {
                when (random.nextInt(3)) {
                    0 -> if (local.isNotEmpty()) local.removeAt(random.nextInt(local.size))
                    1 -> local.add(random.nextInt(local.size + 1), LocalRow(next++, null, null))
                    else -> if (local.size > 1) {
                        val row = local.removeAt(random.nextInt(local.size))
                        local.add(random.nextInt(local.size + 1), row)
                    }
                }
            }
            var fresh = 0
            val ops = diffOps(local, snapshot) { "new${fresh++}" }
            // the new rows get the ids handed out, in the order they were made
            var handed = 0
            val wanted = local.map { it.entryId ?: "new${handed++}" }
            applyOps(server, ops)
            assertEquals("round $round", wanted, server)
        }
    }

    @Test
    fun `moving one song sends one move and nothing else`() {
        val rows = (0 until 10).map { LocalRow(it, "e$it", "%05d".format(it)) }.toMutableList()
        val moved = rows.removeAt(7)
        rows.add(2, moved)
        val ops = diffOps(rows, SharedSnapshot(entries = (0 until 10).map { "e$it" }.toSet())) { error("no new ids") }
        assertEquals(listOf(SharedOp(SharedOp.Kind.Move, "e7", 7, Placement.After("e1"))), ops)
    }

    @Test
    fun `songs this phone never had are not taken for deletions`() {
        val rows = listOf(LocalRow(0, "a", "1"), LocalRow(1, "b", "2"))
        val snapshot = SharedSnapshot(entries = setOf("a", "b", "c"), missing = setOf("c"))
        assertEquals(emptyList<SharedOp>(), diffOps(rows, snapshot) { error("no new ids") })
    }

    @Test
    fun `longest increasing run`() {
        // [1, 0, 2, 3] has two runs of three; either is right as long as it's that long and really increases
        val values = listOf(1, 0, 2, 3)
        val run = longestIncreasing(values)
        assertEquals(3, run.size)
        assertEquals(run.sorted(), run)
        assertEquals(run.map(values::get).sorted(), run.map(values::get))
        assertEquals(emptyList<Int>(), longestIncreasing(emptyList()))
        assertEquals(listOf(0), longestIncreasing(listOf(5)))
    }
}
