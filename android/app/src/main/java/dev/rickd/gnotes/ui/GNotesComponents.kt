package dev.rickd.gnotes.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.dp

enum class NoteGlyph { NOTE, SEARCH, ADD, CLOUD, SHIELD, REFRESH, RECOVERY, SIGN_OUT }

@Composable
fun NoteSymbol(glyph: NoteGlyph, modifier: Modifier = Modifier) {
    val ink = LocalContentColor.current
    Canvas(modifier.size(22.dp)) {
        scale(size.width / 24f, size.height / 24f, pivot = Offset.Zero) {
            fun line(x1: Float, y1: Float, x2: Float, y2: Float) =
                drawLine(ink, Offset(x1, y1), Offset(x2, y2), 1.65f, StrokeCap.Round)
            when (glyph) {
                NoteGlyph.NOTE -> {
                    drawRoundRect(ink, Offset(5f, 3f), Size(14f, 18f), CornerRadius(2f), style = Stroke(1.65f))
                    line(9f, 8f, 15f, 8f); line(9f, 12f, 15f, 12f); line(9f, 16f, 13f, 16f)
                }
                NoteGlyph.SEARCH -> { drawCircle(ink, 6.5f, Offset(10.5f, 10.5f), style = Stroke(1.65f)); line(15.5f, 15.5f, 21f, 21f) }
                NoteGlyph.ADD -> { line(12f, 5f, 12f, 19f); line(5f, 12f, 19f, 12f) }
                NoteGlyph.SHIELD -> {
                    val path = Path().apply { moveTo(12f, 3f); lineTo(20f, 6f); lineTo(19f, 13f); quadraticTo(18f, 18f, 12f, 21f); quadraticTo(6f, 18f, 5f, 13f); lineTo(4f, 6f); close() }
                    drawPath(path, ink, style = Stroke(1.65f)); line(8.5f, 12f, 11f, 14.5f); line(11f, 14.5f, 16f, 9.5f)
                }
                NoteGlyph.CLOUD -> {
                    val path = Path().apply { moveTo(6f, 18f); cubicTo(0f, 18f, 1f, 9f, 7f, 10f); cubicTo(7f, 2f, 19f, 2f, 19f, 11f); cubicTo(25f, 10f, 25f, 18f, 19f, 18f); close() }
                    drawPath(path, ink, style = Stroke(1.65f))
                }
                NoteGlyph.REFRESH -> { drawArc(ink, 35f, 285f, false, Offset(4f, 4f), Size(16f, 16f), style = Stroke(1.65f, cap = StrokeCap.Round)); line(20f, 4f, 20f, 10f); line(20f, 10f, 14f, 10f) }
                NoteGlyph.RECOVERY -> { drawRoundRect(ink, Offset(4f, 6f), Size(16f, 15f), CornerRadius(2f), style = Stroke(1.65f)); line(3f, 3f, 21f, 3f); line(9f, 11f, 15f, 11f) }
                NoteGlyph.SIGN_OUT -> { line(10f, 4f, 5f, 4f); line(5f, 4f, 5f, 20f); line(5f, 20f, 10f, 20f); line(10f, 12f, 21f, 12f); line(17f, 8f, 21f, 12f); line(21f, 12f, 17f, 16f) }
            }
        }
    }
}

@Composable
fun GNotesBrand(subtitle: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(color = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary,
            shape = RoundedCornerShape(13.dp)) {
            Box(Modifier.size(42.dp), contentAlignment = Alignment.Center) { NoteSymbol(NoteGlyph.NOTE) }
        }
        Column {
            Text("GNotes", style = MaterialTheme.typography.titleLarge)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun NoteBadge(text: String, glyph: NoteGlyph = NoteGlyph.SHIELD) {
    Surface(color = MaterialTheme.colorScheme.secondaryContainer, contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        shape = RoundedCornerShape(50)) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            NoteSymbol(glyph, Modifier.size(15.dp))
            Text(text, style = MaterialTheme.typography.labelSmall)
        }
    }
}
