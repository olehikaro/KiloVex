package dev.oleghikaro.kilovex.ui.components

import android.graphics.Path as AndroidPath
import android.graphics.RectF
import android.graphics.Region
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.oleghikaro.kilovex.domain.MuscleIntensity
import dev.oleghikaro.kilovex.ui.theme.KiloColors

private const val VIEW_W = 200f
private const val VIEW_H = 420f

enum class BodyViewMode { FRONT, BACK, BOTH }

private data class MuscleRegionShape(
    val muscleId: String,
    val path: AndroidPath
) {
    val region: Region = run {
        val bounds = RectF()
        path.computeBounds(bounds, true)
        val r = Region()
        r.setPath(
            path,
            Region(
                bounds.left.toInt() - 1,
                bounds.top.toInt() - 1,
                bounds.right.toInt() + 2,
                bounds.bottom.toInt() + 2
            )
        )
        r
    }
}

/**
 * Smooth closed organic loop using quadratic Bezier midpoints (Catmull-like curve)
 * so every silhouette and muscle group looks sculpted rather than blocky.
 */
private fun smoothClosed(vararg pts: Pair<Float, Float>): AndroidPath = AndroidPath().apply {
    val n = pts.size
    fun mid(a: Pair<Float, Float>, b: Pair<Float, Float>) =
        ((a.first + b.first) * 0.5f) to ((a.second + b.second) * 0.5f)
    val start = mid(pts[n - 1], pts[0])
    moveTo(start.first, start.second)
    for (i in 0 until n) {
        val cur = pts[i]
        val next = pts[(i + 1) % n]
        val m = mid(cur, next)
        quadTo(cur.first, cur.second, m.first, m.second)
    }
    close()
}

private fun oval(cx: Float, cy: Float, rx: Float, ry: Float): AndroidPath = AndroidPath().apply {
    addOval(cx - rx, cy - ry, cx + rx, cy + ry, AndroidPath.Direction.CW)
}

private fun mirror(points: List<Pair<Float, Float>>): List<Pair<Float, Float>> =
    points.map { (VIEW_W - it.first) to it.second }

private fun bothSides(id: String, leftPoints: List<Pair<Float, Float>>): List<MuscleRegionShape> = listOf(
    MuscleRegionShape(id, smoothClosed(*leftPoints.toTypedArray())),
    MuscleRegionShape(id, smoothClosed(*mirror(leftPoints).toTypedArray()))
)

private fun buildHeadAndTorsoSilhouette(): List<AndroidPath> = listOf(
    // Head
    oval(100f, 34f, 17f, 22f),
    // Neck + upper trap collar
    smoothClosed(
        89f to 52f, 111f to 52f,
        118f to 70f, 100f to 74f, 82f to 70f
    ),
    // Sculpted athletic torso (broad shoulders, V-taper waist, hips)
    smoothClosed(
        60f to 72f, 100f to 68f, 140f to 72f,
        158f to 88f, 152f to 116f, 140f to 132f,
        135f to 176f, 138f to 212f, 134f to 234f,
        100f to 244f,
        66f to 234f, 62f to 212f, 65f to 176f,
        60f to 132f, 48f to 116f, 42f to 88f
    ),
    // Left arm
    smoothClosed(
        48f to 80f, 58f to 108f, 50f to 150f, 43f to 176f,
        34f to 218f, 22f to 220f, 20f to 206f, 28f to 164f,
        32f to 122f, 36f to 94f
    ),
    // Right arm
    smoothClosed(
        152f to 80f, 142f to 108f, 150f to 150f, 157f to 176f,
        166f to 218f, 178f to 220f, 180f to 206f, 172f to 164f,
        168f to 122f, 164f to 94f
    ),
    // Left leg
    smoothClosed(
        64f to 226f, 96f to 232f, 96f to 274f, 92f to 318f,
        92f to 356f, 87f to 402f, 71f to 404f, 66f to 362f,
        61f to 322f, 56f to 270f
    ),
    // Right leg
    smoothClosed(
        136f to 226f, 104f to 232f, 104f to 274f, 108f to 318f,
        108f to 356f, 113f to 402f, 129f to 404f, 134f to 362f,
        139f to 322f, 144f to 270f
    )
)

private fun buildFrontMuscles(): List<MuscleRegionShape> = buildList {
    // Rounded Side Delts
    addAll(bothSides("side_delts", listOf(42f to 82f, 52f to 74f, 54f to 98f, 44f to 112f, 36f to 102f)))
    // Front Delts
    addAll(bothSides("front_delts", listOf(52f to 74f, 65f to 80f, 64f to 102f, 54f to 110f, 49f to 94f)))
    // Sculpted Pecs (clean sternum cleft)
    addAll(bothSides("chest", listOf(66f to 82f, 86f to 82f, 98f to 88f, 98f to 114f, 84f to 122f, 64f to 116f, 60f to 98f)))
    // Biceps (curved peak)
    addAll(bothSides("biceps", listOf(42f to 116f, 54f to 116f, 52f to 144f, 45f to 162f, 35f to 156f, 35f to 132f)))
    // Forearms
    addAll(bothSides("forearms", listOf(33f to 164f, 44f to 166f, 39f to 194f, 32f to 214f, 23f to 212f, 25f to 188f)))
    // Abs (tapered athletic midsection)
    add(MuscleRegionShape("abs", smoothClosed(80f to 126f, 120f to 126f, 122f to 162f, 114f to 198f, 100f to 214f, 86f to 198f, 78f to 162f)))
    // Quads (contoured teardrop sweep)
    addAll(bothSides("quads", listOf(63f to 232f, 82f to 234f, 95f to 244f, 93f to 286f, 88f to 312f, 72f to 314f, 62f to 292f, 58f to 260f)))
    // Front calves hint
    addAll(bothSides("calves", listOf(66f to 326f, 89f to 326f, 91f to 354f, 85f to 386f, 72f to 386f, 66f to 354f)))
}

private fun buildBackMuscles(): List<MuscleRegionShape> = buildList {
    // Traps (diamond upper back)
    add(MuscleRegionShape("traps", smoothClosed(88f to 62f, 112f to 62f, 132f to 80f, 118f to 104f, 100f to 122f, 82f to 104f, 68f to 80f)))
    // Rear Delts
    addAll(bothSides("rear_delts", listOf(42f to 82f, 56f to 74f, 68f to 84f, 60f to 108f, 44f to 108f, 38f to 96f)))
    // Lats (V-taper wing sweep)
    addAll(bothSides("lats", listOf(60f to 112f, 80f to 122f, 86f to 156f, 80f to 180f, 66f to 168f, 58f to 136f)))
    // Mid Back (rhomboids)
    add(MuscleRegionShape("mid_back", smoothClosed(82f to 112f, 100f to 108f, 118f to 112f, 115f to 154f, 100f to 158f, 85f to 154f)))
    // Lower Back (erectors)
    add(MuscleRegionShape("lower_back", smoothClosed(83f to 158f, 117f to 158f, 118f to 192f, 100f to 200f, 82f to 192f)))
    // Triceps (horseshoe curve)
    addAll(bothSides("triceps", listOf(40f to 114f, 53f to 116f, 51f to 148f, 44f to 164f, 33f to 158f, 33f to 132f)))
    // Forearms (back)
    addAll(bothSides("forearms", listOf(32f to 166f, 43f to 168f, 38f to 194f, 31f to 214f, 22f to 212f, 24f to 188f)))
    // Glutes (rounded sculpted)
    addAll(bothSides("glutes", listOf(66f to 198f, 99f to 200f, 99f to 238f, 84f to 246f, 62f to 236f, 60f to 214f)))
    // Hamstrings
    addAll(bothSides("hamstrings", listOf(64f to 246f, 94f to 246f, 93f to 284f, 88f to 312f, 70f to 312f, 62f to 284f)))
    // Calves (gastrocnemius diamond)
    addAll(bothSides("calves", listOf(66f to 322f, 90f to 322f, 92f to 350f, 84f to 386f, 72f to 386f, 65f to 350f)))
}

fun muscleIntensityColor(intensity: MuscleIntensity): Color = when (intensity) {
    MuscleIntensity.HIGH -> KiloColors.Crimson
    MuscleIntensity.MEDIUM -> KiloColors.Ember
    MuscleIntensity.LOW -> KiloColors.Amber
    MuscleIntensity.NONE -> KiloColors.MuscleIdle
}

@Composable
fun MuscleHeatmap(
    intensities: Map<String, MuscleIntensity>,
    modifier: Modifier = Modifier,
    viewMode: BodyViewMode = BodyViewMode.BOTH,
    selectedMuscleId: String? = null,
    highlightedMuscleIds: Set<String> = emptySet(),
    showLegend: Boolean = true,
    onMuscleClick: ((String) -> Unit)? = null
) {
    val silhouette = remember { buildHeadAndTorsoSilhouette() }
    val frontShapes = remember { buildFrontMuscles() }
    val backShapes = remember { buildBackMuscles() }

    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        when (viewMode) {
            BodyViewMode.FRONT -> SingleBodyCanvas(
                label = "СПЕРЕДИ",
                silhouette = silhouette,
                shapes = frontShapes,
                intensities = intensities,
                selectedMuscleId = selectedMuscleId,
                highlightedMuscleIds = highlightedMuscleIds,
                onMuscleClick = onMuscleClick,
                modifier = Modifier.fillMaxWidth(0.54f).aspectRatio(VIEW_W / VIEW_H)
            )
            BodyViewMode.BACK -> SingleBodyCanvas(
                label = "СЗАДИ",
                silhouette = silhouette,
                shapes = backShapes,
                intensities = intensities,
                selectedMuscleId = selectedMuscleId,
                highlightedMuscleIds = highlightedMuscleIds,
                onMuscleClick = onMuscleClick,
                modifier = Modifier.fillMaxWidth(0.54f).aspectRatio(VIEW_W / VIEW_H)
            )
            BodyViewMode.BOTH -> Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
            ) {
                SingleBodyCanvas(
                    label = "СПЕРЕДИ",
                    silhouette = silhouette,
                    shapes = frontShapes,
                    intensities = intensities,
                    selectedMuscleId = selectedMuscleId,
                    highlightedMuscleIds = highlightedMuscleIds,
                    onMuscleClick = onMuscleClick,
                    modifier = Modifier.weight(1f).aspectRatio(VIEW_W / VIEW_H)
                )
                SingleBodyCanvas(
                    label = "СЗАДИ",
                    silhouette = silhouette,
                    shapes = backShapes,
                    intensities = intensities,
                    selectedMuscleId = selectedMuscleId,
                    highlightedMuscleIds = highlightedMuscleIds,
                    onMuscleClick = onMuscleClick,
                    modifier = Modifier.weight(1f).aspectRatio(VIEW_W / VIEW_H)
                )
            }
        }

        if (showLegend) {
            Row(
                modifier = Modifier.padding(top = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LegendDot(KiloColors.Crimson, "Сильно")
                LegendDot(KiloColors.Ember, "Средне")
                LegendDot(KiloColors.Amber, "Слабо")
                LegendDot(KiloColors.MuscleIdle, "Отдых")
            }
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(color))
        Text(text = label, color = KiloColors.TextSecondary, fontSize = 11.sp)
    }
}

@Composable
private fun SingleBodyCanvas(
    label: String,
    silhouette: List<AndroidPath>,
    shapes: List<MuscleRegionShape>,
    intensities: Map<String, MuscleIntensity>,
    selectedMuscleId: String?,
    highlightedMuscleIds: Set<String>,
    onMuscleClick: ((String) -> Unit)?,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label,
            color = KiloColors.TextMuted,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.8.sp,
            modifier = Modifier.padding(bottom = 2.dp)
        )
        Canvas(
            modifier = Modifier
                .weight(1f)
                .fillMaxSize()
                .then(
                    if (onMuscleClick != null) {
                        Modifier.pointerInput(shapes) {
                            detectTapGestures { offset ->
                                val scale = minOf(size.width / VIEW_W, size.height / VIEW_H)
                                val dx = (size.width - VIEW_W * scale) / 2f
                                val dy = (size.height - VIEW_H * scale) / 2f
                                val vx = ((offset.x - dx) / scale).toInt()
                                val vy = ((offset.y - dy) / scale).toInt()
                                val hit = shapes.lastOrNull { it.region.contains(vx, vy) }
                                if (hit != null) {
                                    onMuscleClick(hit.muscleId)
                                }
                            }
                        }
                    } else Modifier
                )
        ) {
            val s = minOf(size.width / VIEW_W, size.height / VIEW_H)
            val dx = (size.width - VIEW_W * s) / 2f
            val dy = (size.height - VIEW_H * s) / 2f

            translate(left = dx, top = dy) {
                scale(scaleX = s, scaleY = s, pivot = Offset.Zero) {
                    // Body silhouette
                    for (p in silhouette) {
                        val cp = p.asComposePath()
                        drawPath(cp, color = KiloColors.BodySilhouette)
                        drawPath(
                            cp,
                            color = KiloColors.MuscleOutline.copy(alpha = 0.5f),
                            style = Stroke(width = 1.4f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                    }
                    // Muscle regions
                    for (shape in shapes) {
                        val cp = shape.path.asComposePath()
                        val isSelected = shape.muscleId == selectedMuscleId || shape.muscleId in highlightedMuscleIds
                        val intensity = intensities[shape.muscleId] ?: MuscleIntensity.NONE
                        val baseColor = muscleIntensityColor(intensity)
                        val fillColor = when {
                            isSelected && intensity == MuscleIntensity.NONE -> KiloColors.Crimson.copy(alpha = 0.42f)
                            else -> baseColor
                        }
                        drawPath(cp, color = fillColor)
                        drawPath(
                            cp,
                            color = if (isSelected) Color.White else KiloColors.AmoledBlack.copy(alpha = 0.72f),
                            style = Stroke(
                                width = if (isSelected) 2.2f else 1.1f,
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round
                            )
                        )
                    }
                }
            }
        }
    }
}
