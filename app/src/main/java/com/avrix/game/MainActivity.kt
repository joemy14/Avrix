package com.avrix.game

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

// ---------- palette ----------
private val Thinking = Color(0xFF1B2A4A)
private val Calm = Color(0xFF7DAED3)
private val Orange = Color(0xFFD97757)
private val CellBg = Color(0xFF243656)
private val TextC = Color(0xFFEAF2F8)
private val Muted = Color(0xFF8FA3BA)

// ---------- helpers ----------
enum class GameType { FIT, SLIDE, ROTATE, LIGHTS, SORT }

fun nb(r: Int, c: Int, n: Int): List<Pair<Int, Int>> =
    listOf(r - 1 to c, r + 1 to c, r to c - 1, r to c + 1).filter { it.first in 0 until n && it.second in 0 until n }

fun normalize(cells: List<Pair<Int, Int>>): List<Pair<Int, Int>> {
    val mr = cells.minOf { it.first }
    val mc = cells.minOf { it.second }
    return cells.map { (it.first - mr) to (it.second - mc) }.sortedWith(compareBy({ it.first }, { it.second }))
}

fun rot(cells: List<Pair<Int, Int>>): List<Pair<Int, Int>> = normalize(cells.map { it.second to -it.first })

fun fmt(ms: Long): String {
    val s = ms / 1000
    return "${s / 60}:${(s % 60).toString().padStart(2, '0')}"
}

// ---------- board models (Compose state so the UI animates on change) ----------
class Piece(cells: List<Pair<Int, Int>>) {
    var cells by mutableStateOf(cells)
    var used by mutableStateOf(false)
}

class FitBoard(val n: Int, val region: Set<Int>, p: List<Piece>) {
    val pieces = mutableStateListOf<Piece>().apply { addAll(p) }
    val placed = mutableStateMapOf<Int, Int>()
    var sel by mutableStateOf<Int?>(null)
}

class SlideBoard(val s: Int, t: List<Int>) {
    val tiles = mutableStateListOf<Int>().apply { addAll(t) }
}

class RotBoard(val n: Int, t: List<Int>) {
    val turns = mutableStateListOf<Int>().apply { addAll(t) }
}

class LightBoard(val n: Int, o: List<Boolean>) {
    val on = mutableStateListOf<Boolean>().apply { addAll(o) }
}

class SortBoard(v: List<Int>) {
    val vals = mutableStateListOf<Int>().apply { addAll(v) }
    var sel by mutableStateOf<Int?>(null)
}

// ---------- game logic ----------
class Game {
    var round by mutableIntStateOf(0)
    var ease by mutableIntStateOf(0)
    var type by mutableStateOf(GameType.FIT)
    var solved by mutableStateOf(false)
    var message by mutableStateOf("")
    var startMs by mutableLongStateOf(0L)
    var solveMs by mutableLongStateOf(0L)
    var fitB by mutableStateOf<FitBoard?>(null)
    var slideB by mutableStateOf<SlideBoard?>(null)
    var rotB by mutableStateOf<RotBoard?>(null)
    var lightB by mutableStateOf<LightBoard?>(null)
    var sortB by mutableStateOf<SortBoard?>(null)

    private var lastType: GameType? = null
    private val level get() = max(1, round - ease * 2)

    fun nextRound() {
        round++
        ease = max(0, ease - 1)                       // difficulty climbs back after an easy restart
        val r = Random(System.nanoTime())
        build(GameType.entries.filter { it != lastType }.random(r), r.nextLong())
    }

    fun restart() {
        ease = min(ease + 1, round)                   // stuck? the next try is gentler
        build(type, System.nanoTime())
        if (ease > 0) message = "Easier version. Give it another go."
    }

    private fun build(t: GameType, seed: Long) {
        val r = Random(seed)
        lastType = t; type = t; solved = false; startMs = System.currentTimeMillis()
        when (t) {
            GameType.FIT -> buildFit(r)
            GameType.SLIDE -> buildSlide(r)
            GameType.ROTATE -> buildRot(r)
            GameType.LIGHTS -> buildLights(r)
            GameType.SORT -> buildSort(r)
        }
    }

    private fun finish() {
        solved = true
        solveMs = System.currentTimeMillis() - startMs
        message = "Solved. Nice."
    }

    // ---- block fit ----
    private fun buildFit(r: Random) {
        val n = 7
        val size = min(30, 12 + level * 2 + r.nextInt(3))
        val region = mutableSetOf(3 * n + 3)
        val grow = mutableListOf(3 to 3)
        while (region.size < size) {
            val (cr, cc) = grow.random(r)
            val cand = nb(cr, cc, n).filter { it.first * n + it.second !in region }
            if (cand.isEmpty()) continue
            val (a, b) = cand.random(r)
            region.add(a * n + b); grow.add(a to b)
        }
        val left = region.toMutableSet()
        val pieces = mutableListOf<Piece>()
        while (left.isNotEmpty()) {
            val s = left.random(r)
            val piece = mutableListOf((s / n) to (s % n))
            left.remove(s)
            val want = 2 + r.nextInt(4)
            while (piece.size < want) {
                val cand = piece.flatMap { nb(it.first, it.second, n) }
                    .filter { it.first * n + it.second in left && it !in piece }.distinct()
                if (cand.isEmpty()) break
                val (x, y) = cand.random(r)
                piece.add(x to y); left.remove(x * n + y)
            }
            pieces.add(Piece(normalize(piece)))
        }
        pieces.shuffle(r)
        fitB = FitBoard(n, region, pieces)
        message = "Tap a block to pick it up, then tap the board to place it. Tap it again to turn it."
    }

    fun fitTap(i: Int) {
        val b = fitB ?: return
        if (solved) return
        b.placed[i]?.let { owner ->                    // tap a placed block to lift it back
            b.placed.keys.filter { b.placed[it] == owner }.forEach { b.placed.remove(it) }
            b.pieces[owner].used = false
            b.sel = null
            return
        }
        val sel = b.sel ?: return
        if (i !in b.region) return
        val p = b.pieces[sel]
        val ar = i / b.n - p.cells[0].first
        val ac = i % b.n - p.cells[0].second
        val target = p.cells.map { (ar + it.first) to (ac + it.second) }
        val ok = target.all { (r, c) ->
            r in 0 until b.n && c in 0 until b.n && (r * b.n + c) in b.region && !b.placed.containsKey(r * b.n + c)
        }
        if (!ok) { message = "That block does not fit there."; return }
        target.forEach { (r, c) -> b.placed[r * b.n + c] = sel }
        p.used = true
        b.sel = null
        if (b.region.all { b.placed.containsKey(it) }) finish()
        else message = "Placed. The rest of the blocks moved up."
    }

    fun fitPiece(idx: Int) {
        val b = fitB ?: return
        if (solved || b.pieces[idx].used) return
        if (b.sel == idx) b.pieces[idx].cells = rot(b.pieces[idx].cells)
        b.sel = idx
    }

    // ---- slide ----
    private fun buildSlide(r: Random) {
        val s = if (level >= 5) 5 else 4
        val n = s * s
        val tiles = (1 until n).toMutableList().apply { add(0) }
        var blank = n - 1
        var prev = -1
        repeat(250 + level * 60) {
            val to = nb(blank / s, blank % s, s).map { it.first * s + it.second }.filter { it != prev }.random(r)
            tiles[blank] = tiles[to]; tiles[to] = 0
            prev = blank; blank = to
        }
        slideB = SlideBoard(s, tiles)
        message = "Swipe a tile toward the gap, or tap a tile in the same row or column as the gap."
    }

    // moves the whole line from tile i into the gap, like the web version
    private fun slideLine(b: SlideBoard, i: Int): Boolean {
        val t = b.tiles
        val s = b.s
        val gap = t.indexOf(0)
        val sameRow = i / s == gap / s
        val sameCol = i % s == gap % s
        if (i == gap || !(sameRow || sameCol)) return false
        val d = gap - i
        val step = if (sameRow) Integer.signum(d) else Integer.signum(d) * s
        var p = gap
        while (p != i) { val q = p - step; t[p] = t[q]; p = q }
        t[i] = 0
        return true
    }

    fun slideTap(v: Int) {
        val b = slideB ?: return
        if (solved) return
        if (slideLine(b, b.tiles.indexOf(v))) afterSlide(b)
    }

    fun slideSwipe(v: Int, dx: Float, dy: Float) {
        val b = slideB ?: return
        if (solved) return
        val i = b.tiles.indexOf(v)
        val gap = b.tiles.indexOf(0)
        val ri = i / b.s; val ci = i % b.s; val rg = gap / b.s; val cg = gap % b.s
        val horiz = abs(dx) > abs(dy)
        val ok = if (horiz) ri == rg && Integer.signum(cg - ci) == (if (dx > 0) 1 else -1)
                 else ci == cg && Integer.signum(rg - ri) == (if (dy > 0) 1 else -1)
        if (!ok) { message = "The gap is not that way from this tile."; return }
        if (slideLine(b, i)) afterSlide(b)
    }

    private fun afterSlide(b: SlideBoard) {
        if (b.tiles.withIndex().all { (k, v) -> v == (k + 1) % (b.s * b.s) }) finish()
    }

    // ---- rotate ----
    private fun buildRot(r: Random) {
        val n = min(5, 3 + level / 3)
        var t: List<Int>
        do { t = List(n * n) { r.nextInt(4) } } while (t.all { it == 0 })
        rotB = RotBoard(n, t)
        message = "Tap an arrow to turn it. Make every arrow point up."
    }

    fun rotTap(i: Int) {
        val b = rotB ?: return
        if (solved) return
        b.turns[i] = b.turns[i] + 1
        if (b.turns.all { it % 4 == 0 }) finish()
    }

    // ---- lights ----
    private fun buildLights(r: Random) {
        val n = 5
        val b = LightBoard(n, List(n * n) { false })
        repeat(min(22, 6 + level * 2 + r.nextInt(3))) { flip(b, r.nextInt(n * n)) }
        if (b.on.none { it }) flip(b, 0)
        lightB = b
        message = "Tap a light to flip it and the lights next to it. Turn them all off."
    }

    private fun flip(b: LightBoard, i: Int) {
        val r = i / b.n; val c = i % b.n
        (listOf(r to c) + nb(r, c, b.n)).forEach { val k = it.first * b.n + it.second; b.on[k] = !b.on[k] }
    }

    fun lightTap(i: Int) {
        val b = lightB ?: return
        if (solved) return
        flip(b, i)
        if (b.on.none { it }) finish()
    }

    // ---- sort ----
    private fun buildSort(r: Random) {
        val n = min(9, 5 + level / 2)
        val sorted = (1..n).toList()
        var v: List<Int>
        do { v = sorted.shuffled(r) } while (v == sorted)
        sortB = SortBoard(v)
        message = "Tap one bar, then another, to swap them. Sort from short to tall."
    }

    fun sortTap(i: Int) {
        val b = sortB ?: return
        if (solved) return
        val sel = b.sel
        when {
            sel == null -> b.sel = i
            sel == i -> b.sel = null
            else -> {
                val t = b.vals[sel]; b.vals[sel] = b.vals[i]; b.vals[i] = t
                b.sel = null
                if (b.vals.withIndex().all { (k, x) -> x == k + 1 }) finish()
            }
        }
    }
}

// ---------- UI ----------
fun cellSize(n: Int, w: Dp, h: Dp, gap: Dp): Dp =
    minOf((w - gap * (n - 1)) / n, (h - gap * (n - 1)) / n, 90.dp).coerceAtLeast(30.dp)

@Composable
fun AvrixScreen(game: Game) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(game.startMs) {
        while (!game.solved) { now = System.currentTimeMillis(); delay(250) }
    }
    val elapsed = if (game.solved) game.solveMs else now - game.startMs

    Column(Modifier.fillMaxSize().background(Thinking).systemBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Avrix", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = TextC)
            Text("Round ${game.round} · ${fmt(elapsed)}", color = Muted, fontSize = 15.sp)
        }
        Row(Modifier.weight(1f).fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    BoardArea(game, maxWidth, maxHeight)
                }
                AnimatedContent(targetState = game.message, label = "msg") { m ->
                    Text(m, color = Muted, fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp))
                }
            }
            Column(Modifier.width(200.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                game.fitB?.let { if (game.type == GameType.FIT) Tray(it, game) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { game.restart() }) { Text("Restart") }
                    AnimatedVisibility(visible = game.solved) {
                        Button(onClick = { game.nextRound() }, colors = ButtonDefaults.buttonColors(containerColor = Orange)) {
                            Text("Next round")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun BoardArea(game: Game, w: Dp, h: Dp) {
    val bounce by animateFloatAsState(
        targetValue = if (game.solved) 1.04f else 1f,
        animationSpec = spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessLow), label = "bounce"
    )
    Box(Modifier.graphicsLayer { scaleX = bounce; scaleY = bounce }) {
        when (game.type) {
            GameType.FIT -> game.fitB?.let { FitView(it, game, w, h) }
            GameType.SLIDE -> game.slideB?.let { SlideView(it, game, w, h) }
            GameType.ROTATE -> game.rotB?.let { RotView(it, game, w, h) }
            GameType.LIGHTS -> game.lightB?.let { LightView(it, game, w, h) }
            GameType.SORT -> game.sortB?.let { SortView(it, game, w, h) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Tray(b: FitBoard, game: Game) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        b.pieces.forEachIndexed { idx, p ->
            AnimatedVisibility(visible = !p.used, exit = fadeOut() + shrinkVertically()) {
                PieceChip(p, selected = b.sel == idx) { game.fitPiece(idx) }
            }
        }
    }
}

@Composable
fun PieceChip(p: Piece, selected: Boolean, onClick: () -> Unit) {
    val h = p.cells.maxOf { it.first } + 1
    val w = p.cells.maxOf { it.second } + 1
    Column(
        Modifier.clip(RoundedCornerShape(8.dp)).background(CellBg)
            .border(2.dp, if (selected) Calm else Color.Transparent, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick).padding(5.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        for (r in 0 until h) Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            for (c in 0 until w) Box(
                Modifier.size(12.dp).clip(RoundedCornerShape(2.dp))
                    .background(if (p.cells.contains(r to c)) Calm else Color.Transparent)
            )
        }
    }
}

@Composable
fun FitView(b: FitBoard, game: Game, w: Dp, h: Dp) {
    val gap = 4.dp
    val cs = cellSize(b.n, w, h, gap)
    Column(verticalArrangement = Arrangement.spacedBy(gap)) {
        for (r in 0 until b.n) Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
            for (c in 0 until b.n) {
                val i = r * b.n + c
                val inRegion = i in b.region
                val placed = b.placed.containsKey(i)
                val color by animateColorAsState(
                    targetValue = when {
                        !inRegion -> Color.Transparent
                        placed -> if (game.solved) Orange else Calm
                        else -> CellBg
                    },
                    animationSpec = tween(220), label = "fit"
                )
                Box(
                    Modifier.size(cs).clip(RoundedCornerShape(6.dp)).background(color)
                        .then(if (inRegion) Modifier.clickable(enabled = !game.solved) { game.fitTap(i) } else Modifier)
                )
            }
        }
    }
}

@Composable
fun SlideView(b: SlideBoard, game: Game, w: Dp, h: Dp) {
    val gap = 6.dp
    val s = b.s
    val cs = cellSize(s, w, h, gap)
    val step = cs + gap
    Box(Modifier.size(cs * s + gap * (s - 1))) {
        for (v in 1 until s * s) key(v) {
            val idx = b.tiles.indexOf(v)
            val x by animateDpAsState(step * (idx % s), spring(stiffness = Spring.StiffnessMediumLow), label = "x")
            val y by animateDpAsState(step * (idx / s), spring(stiffness = Spring.StiffnessMediumLow), label = "y")
            Box(
                Modifier.offset(x, y).size(cs).clip(RoundedCornerShape(6.dp))
                    .background(if (game.solved) Orange else Calm)
                    .pointerInput(v) {
                        var dx = 0f
                        var dy = 0f
                        detectDragGestures(
                            onDragStart = { dx = 0f; dy = 0f },
                            onDrag = { change, drag -> change.consume(); dx += drag.x; dy += drag.y },
                                                        onDragEnd = { if (abs(dx) + abs(dy) > 24.dp.toPx()) game.slideSwipe(v, dx, dy) }
                        )
                    }
                    .clickable(enabled = !game.solved) { game.slideTap(v) },
                contentAlignment = Alignment.Center
            ) {
                Text("$v", color = Thinking, fontWeight = FontWeight.Bold, fontSize = (cs.value * 0.38f).sp)
            }
        }
    }
}

@Composable
fun RotView(b: RotBoard, game: Game, w: Dp, h: Dp) {
    val gap = 6.dp
    val cs = cellSize(b.n, w, h, gap)
    Column(verticalArrangement = Arrangement.spacedBy(gap)) {
        for (r in 0 until b.n) Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
            for (c in 0 until b.n) {
                val i = r * b.n + c
                val deg by animateFloatAsState(targetValue = b.turns[i] * 90f, animationSpec = tween(260), label = "rot")
                Box(
                    Modifier.size(cs).clip(RoundedCornerShape(6.dp)).background(CellBg)
                        .clickable(enabled = !game.solved) { game.rotTap(i) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "↑", fontSize = (cs.value * 0.5f).sp,
                        color = if (game.solved) Orange else Calm,
                        modifier = Modifier.graphicsLayer { rotationZ = deg }
                    )
                }
            }
        }
    }
}

@Composable
fun LightView(b: LightBoard, game: Game, w: Dp, h: Dp) {
    val gap = 6.dp
    val cs = cellSize(b.n, w, h, gap)
    Column(verticalArrangement = Arrangement.spacedBy(gap)) {
        for (r in 0 until b.n) Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
            for (c in 0 until b.n) {
                val i = r * b.n + c
                val color by animateColorAsState(
                    targetValue = if (!b.on[i]) CellBg else if (game.solved) Orange else Calm,
                    animationSpec = tween(240), label = "light"
                )
                Box(
                    Modifier.size(cs).clip(RoundedCornerShape(6.dp)).background(color)
                        .clickable(enabled = !game.solved) { game.lightTap(i) }
                )
            }
        }
    }
}

@Composable
fun SortView(b: SortBoard, game: Game, w: Dp, h: Dp) {
    val n = b.vals.size
    val gap = 8.dp
    val barW = (w - gap * (n - 1)) / n
    Row(Modifier.size(w, h), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(gap)) {
        for (i in 0 until n) {
            val v = b.vals[i]
            val height by animateDpAsState(
                targetValue = h * v / n,
                animationSpec = spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMediumLow), label = "bar"
            )
            Box(
                Modifier.width(barW).height(height)
                    .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
                    .background(
                        when {
                            game.solved -> Orange
                            b.sel == i -> Calm
                            else -> CellBg
                        }
                    )
                    .clickable(enabled = !game.solved) { game.sortTap(i) }
            )
        }
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    background = Thinking, surface = Thinking, primary = Orange,
                    onBackground = TextC, onSurface = TextC
                )
            ) {
                val game = remember { Game().apply { nextRound() } }
                AvrixScreen(game)
            }
        }
    }
}
