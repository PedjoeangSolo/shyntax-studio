package studio.shyntax.soundcraft.model

import java.util.UUID
import kotlin.math.roundToInt

data class Knot(val x: Float, val y: Float)

fun List<Knot>.encodeCurve() = joinToString(",") { "${it.x}:${it.y}" }

fun decodeCurve(text: String): List<Knot> = text.split(',').mapNotNull {
    val x = it.substringBefore(':').toFloatOrNull() ?: return@mapNotNull null
    val y = it.substringAfter(':', "").toFloatOrNull() ?: return@mapNotNull null
    if (x in 0f..1f && y in 0f..1f) Knot(x, y) else null
}.distinctBy { it.x }.sortedBy { it.x }

private fun List<Knot>.at(x: Float): Float {
    val i = indexOfFirst { it.x >= x }
    if (i < 0) return last().y
    if (i == 0) return first().y
    val a = this[i - 1]
    val b = this[i]
    return a.y + (b.y - a.y) * (x - a.x) / (b.x - a.x)
}

private fun List<Knot>.crop(from: Float, to: Float): List<Knot> {
    if (isEmpty()) return emptyList()
    return buildList {
        add(Knot(0f, this@crop.at(from)))
        for (point in this@crop) {
            if (point.x > from && point.x < to) add(Knot((point.x - from) / (to - from), point.y))
        }
        add(Knot(1f, this@crop.at(to)))
    }
}

fun Clip.region(from: Float, to: Float, bpm: Float): Clip {
    require(from >= 0f && from < to && to <= 1f)
    val first = (waveformPeaks.size * from).roundToInt()
    val last = (waveformPeaks.size * to).roundToInt()
    return copy(
        startBeat = startBeat + from * lengthBeats,
        lengthBeats = (to - from) * lengthBeats,
        sourceOffset = if (audioFilePath == null) 0f else sourceOffset + from * lengthBeats * 60f / bpm,
        waveformPeaks = waveformPeaks.subList(first, last).toList(),
        levelCurve = levelCurve.crop(from, to),
        panCurve = panCurve.crop(from, to)
    )
}

fun Clip.slice(count: Int, order: List<Int>, bpm: Float): List<Clip> {
    require(audioFilePath != null && count in listOf(2, 4, 8, 16))
    require(order.size == count && order.all { it in 0 until count })
    return order.mapIndexed { index, part ->
        region(part.toFloat() / count, (part + 1f) / count, bpm).copy(
            id = UUID.randomUUID().toString(),
            name = "$name · ${part + 1}",
            startBeat = startBeat + index * lengthBeats / count
        )
    }
}
