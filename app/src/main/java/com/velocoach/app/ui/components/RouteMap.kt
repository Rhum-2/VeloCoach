package com.velocoach.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

/**
 * Trace GPS dessinée en Canvas : aucun service de cartes, aucune clé API,
 * tout est local. La trace est mise à l'échelle dans son cadre.
 */
@Composable
fun RouteMap(
    points: List<Pair<Double, Double>>,
    modifier: Modifier = Modifier,
    lineColor: Color,
    backgroundColor: Color
) {
    Canvas(modifier = modifier) {
        if (points.isEmpty()) return@Canvas
        val minLat = points.minOf { it.first }
        val maxLat = points.maxOf { it.first }
        val minLon = points.minOf { it.second }
        val maxLon = points.maxOf { it.second }
        val latSpan = (maxLat - minLat).coerceAtLeast(1e-6)
        val lonSpan = (maxLon - minLon).coerceAtLeast(1e-6)

        val padding = 12.dp.toPx()
        val w = (size.width - 2 * padding).coerceAtLeast(1f)
        val h = (size.height - 2 * padding).coerceAtLeast(1f)
        // Échelle uniforme pour ne pas déformer le parcours.
        val scale = minOf(w / lonSpan.toFloat(), h / latSpan.toFloat())
        val offsetX = (w - lonSpan.toFloat() * scale) / 2
        val offsetY = (h - latSpan.toFloat() * scale) / 2

        fun project(point: Pair<Double, Double>): Offset {
            val x = offsetX + ((point.second - minLon).toFloat() * scale)
            val y = h - offsetY - ((point.first - minLat).toFloat() * scale)
            return Offset(padding + x, padding + y)
        }

        if (points.size == 1) {
            drawCircle(lineColor, radius = 6f, center = project(points[0]))
            return@Canvas
        }

        val path = Path()
        points.forEachIndexed { index, point ->
            val offset = project(point)
            if (index == 0) path.moveTo(offset.x, offset.y) else path.lineTo(offset.x, offset.y)
        }
        drawPath(
            path = path,
            color = lineColor,
            style = Stroke(width = 5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        val start = project(points.first())
        val end = project(points.last())
        drawCircle(Color(0xFF2E7D32), radius = 8f, center = start)
        drawCircle(Color.White, radius = 3.5f, center = start)
        drawCircle(Color(0xFFC62828), radius = 8f, center = end)
        drawCircle(Color.White, radius = 3.5f, center = end)
    }
}
