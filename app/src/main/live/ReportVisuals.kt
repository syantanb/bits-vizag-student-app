package com.example.live

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
internal fun ReportTable(headers: List<String>, rows: Table) {
    if (headers.isEmpty() || rows.isEmpty()) return
    var page by remember(headers, rows) { mutableIntStateOf(0) }
    val pageSize = 12
    val pageCount = (rows.size + pageSize - 1) / pageSize
    val scroll = rememberScrollState()
    Panel {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val total = maxWidth.coerceAtLeast((headers.size * 102 + 55).dp)
            val requiresScroll=total>maxWidth
            Column {
                if(requiresScroll) Text("Swipe sideways for more columns", style = type.bodySmall,
                    color = palette.onSurfaceVariant, modifier = Modifier.padding(bottom = 8.dp))
                Column(Modifier.horizontalScroll(scroll).width(total)) {
                    @Composable
                    fun Cells(values: List<String>, header: Boolean, alternate: Boolean = false) {
                        val fill = when {
                            header -> palette.primaryContainer
                            alternate -> palette.surfaceVariant.copy(alpha = .48f)
                            else -> palette.surface
                        }
                        Row(Modifier.fillMaxWidth().background(fill).padding(vertical = 10.dp)) {
                            headers.indices.forEach { index ->
                                val value = values.getOrNull(index).orEmpty()
                                Text(
                                    value.ifBlank { if (header) "Column ${index + 1}" else "—" },
                                    Modifier.weight(if (index == 0) 1.55f else 1f).padding(horizontal = 9.dp)
                                        .then(if (header) Modifier else Modifier.semantics {
                                            contentDescription = headers[index] + " " + value
                                        }),
                                    style = if (header) type.labelLarge else type.bodyMedium,
                                    fontWeight = if (header || index == 0) FontWeight.Bold else FontWeight.Normal,
                                    color = if (header) palette.onPrimaryContainer else palette.onSurface
                                )
                            }
                        }
                    }
                    Cells(headers, true)
                    rows.drop(page * pageSize).take(pageSize).forEachIndexed { index, row ->
                        Cells(row, false, index % 2 == 1)
                        HorizontalDivider(color = palette.outlineVariant.copy(alpha = .55f))
                    }
                }
            }
        }
        if (pageCount > 1) {
            Text("Rows ${page * pageSize + 1}–${minOf(rows.size, (page + 1) * pageSize)} of ${rows.size}", style = type.labelMedium)
            AdaptiveColumns(110,
                first = { OutlinedButton({ page-- }, enabled = page > 0) { Text("Previous") } },
                second = { OutlinedButton({ page++ }, enabled = page + 1 < pageCount) { Text("Next") } })
        }
    }
}

internal data class TrendPoint(val time: Long, val percent: Double, val label: String)

@Composable
internal fun AttendanceTrend(points: List<TrendPoint>, goal: Int = 75) {
    if (points.isEmpty()) {
        Text("No attendance percentages are available for this selection.", style = type.bodyMedium)
        return
    }
    var selected by remember(points) { mutableIntStateOf(points.lastIndex) }
    val chosen = points[selected]
    val ink = palette.primary
    val grid = palette.outlineVariant
    val cursor = palette.onSurfaceVariant
    var drawn by remember(points) { mutableStateOf(false) }
    LaunchedEffect(points) { drawn = true }
    val progress by animateFloatAsState(if(drawn) 1f else 0f, tween(360), label = "Trend entrance")
    val span = (points.last().time - points.first().time).coerceAtLeast(1)
    val selectedTime by animateFloatAsState((chosen.time-points.first().time).toFloat()/span, tween(240), label = "Selected date")
    val selectedPercent by animateFloatAsState(chosen.percent.toFloat(), tween(240), label = "Selected attendance")
    Text(guardPercent(chosen.percent), style = type.headlineLarge, fontWeight = FontWeight.Bold)
    Text(chosen.label, style = type.bodyMedium, color = palette.onSurfaceVariant)
    if (points.size < 2) {
        Text("Two dates with attendance are needed for this chart.", style = type.bodyMedium)
        return
    }
    AdaptiveColumns(132, first = { Text("Scale 0–100%", style = type.labelMedium) },
        second = { Text("Dashed line · $goal% goal", style = type.labelMedium) })
    Canvas(Modifier.fillMaxWidth().height(156.dp).semantics {
        contentDescription = "Attendance trend. ${points.size} observations. Lowest ${guardPercent(points.minOf { it.percent })}. " +
            "Highest ${guardPercent(points.maxOf { it.percent })}. Selected ${chosen.label}, ${guardPercent(chosen.percent)}."
    }) {
        val inset = 7.dp.toPx()
        val top = inset
        val bottom = size.height - inset
        fun y(percent: Float) = bottom - percent / 100 * (bottom - top)
        fun x(point: TrendPoint) = inset + (point.time - points.first().time).toFloat() / span * (size.width - inset * 2)
        for (mark in listOf(0, 25, 50, 75, 100)) {
            drawLine(grid, Offset(inset, y(mark.toFloat())), Offset(size.width - inset, y(mark.toFloat())))
        }
        drawLine(cursor, Offset(inset, y(goal.toFloat())), Offset(size.width - inset, y(goal.toFloat())),
            strokeWidth = 1.dp.toPx(), pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(10f, 7f)))
        val line = Path()
        points.forEachIndexed { index, point ->
            if (index == 0) line.moveTo(x(point), y(point.percent.toFloat()))
            else line.lineTo(x(point), y(point.percent.toFloat()))
        }
        val fill = Path().apply {
            addPath(line)
            lineTo(x(points.last()), bottom)
            lineTo(x(points.first()), bottom)
            close()
        }
        drawPath(fill, Brush.verticalGradient(listOf(ink.copy(alpha = .25f), Color.Transparent)), alpha = progress)
        drawPath(line, ink, alpha = progress, style = androidx.compose.ui.graphics.drawscope.Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
        val focusX = inset + selectedTime * (size.width - inset * 2)
        drawLine(cursor.copy(alpha = .5f), Offset(focusX, top), Offset(focusX, bottom))
        drawCircle(ink, 4.dp.toPx(), Offset(focusX, y(selectedPercent)))
    }
    Text("${points.first().label} – ${points.last().label}", style = type.bodySmall, color = palette.onSurfaceVariant)
    AdaptiveColumns(125,
        first = { OutlinedButton({ selected-- }, enabled = selected > 0) { Text("Earlier point") } },
        second = { OutlinedButton({ selected++ }, enabled = selected < points.lastIndex) { Text("Later point") } })
}

@Composable
internal fun SubjectReport(subjects: List<Subject>, goal: Int) {
    var view by remember { mutableIntStateOf(0) }
    var belowOnly by remember { mutableStateOf(false) }
    val shown = remember(subjects, goal, belowOnly) {
        subjects.filter { !belowOnly || (it.count.percent?.let { percent -> percent < goal } == true) }
            .sortedBy { it.count.percent ?: Double.POSITIVE_INFINITY }
    }
    SectionTitle("By subject", "${subjects.size} subjects")
    Panel {
        Segments(listOf("Chart", "Table"), view) { view = it }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Below $goal% only", Modifier.weight(1f), style = type.bodyMedium)
            Switch(belowOnly, { belowOnly = it })
        }
    }
    if (shown.isEmpty()) {
        Text("No subjects are below the selected goal.")
    } else if (view == 1) {
        val rows = remember(shown) {
            shown.map { item ->
                listOf(listOf(item.name, item.code).filter(String::isNotBlank).distinct().joinToString(" · "),
                    item.count.attended.toString(), item.count.total.toString(),
                    (item.count.total - item.count.attended).toString(), guardPercent(item.count.percent))
            }
        }
        ReportTable(listOf("Subject", "Attended", "Held", "Missed", "Calculated %"), rows)
    } else {
        Panel {
            Text("Lowest attendance first · line marks the $goal% goal", style = type.bodySmall)
            shown.forEachIndexed { index, item ->
                if (index > 0) HorizontalDivider()
                Text(item.name, fontWeight = FontWeight.Bold)
                val percent = item.count.percent
                Text(if (percent == null) "No classes held" else
                    "${guardPercent(percent)} · ${item.count.attended} of ${item.count.total} attended" +
                        if (percent < goal) " · Below goal" else "", style = type.bodyMedium)
                if (percent != null) {
                    val fill = if (percent < goal) palette.error else palette.primary
                    val track = palette.surfaceContainerHigh
                    val marker = palette.onSurface
                    var started by remember(item.key) { mutableStateOf(false) }
                    LaunchedEffect(item.key) { started = true }
                    val animated by animateFloatAsState(if (started) percent.toFloat() else 0f,
                        tween(300), label = "Subject attendance")
                    Canvas(Modifier.fillMaxWidth().height(10.dp)) {
                        val radius = size.height / 2
                        val width = (size.width - 2 * radius).coerceAtLeast(0f)
                        drawLine(track, Offset(radius, radius), Offset(radius + width, radius), size.height, StrokeCap.Round)
                        if (animated > 0f) drawLine(fill, Offset(radius, radius),
                            Offset(radius + width * animated / 100, radius), size.height, StrokeCap.Round)
                        val x = radius + width * goal / 100
                        drawLine(marker, Offset(x, 0f), Offset(x, size.height), 2.dp.toPx())
                    }
                }
            }
        }
    }
}

@Composable
internal fun GradeBreakdown(table: Table) {
    val grades = remember(table) {
        val index = table.firstOrNull()?.indexOfFirst { it.equals("Grade", true) } ?: -1
        if (index < 0) emptyMap() else table.drop(1)
            .mapNotNull { it.getOrNull(index)?.takeIf(String::isNotBlank) }
            .groupingBy { it }.eachCount().toSortedMap()
    }
    if (grades.isEmpty()) return
    SectionTitle("Grade distribution")
    Panel {
        Text("Courses by published grade", style = type.bodyMedium, color = palette.onSurfaceVariant)
        val total = grades.values.sum()
        grades.forEach { (grade, count) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(grade, Modifier.weight(1f), fontWeight = FontWeight.Bold)
                Text(if (count == 1) "1 course" else "$count courses", style = type.bodyMedium)
            }
            var visible by remember(grade) { mutableStateOf(false) }
            LaunchedEffect(grade) { visible = true }
            val progress by animateFloatAsState(if (visible) count.toFloat() / total else 0f,
                tween(300), label = "Share of courses with grade $grade")
            LinearProgressIndicator({ progress }, Modifier.fillMaxWidth().height(8.dp),
                color = palette.primary, trackColor = palette.surfaceContainerHigh)
        }
    }
}

