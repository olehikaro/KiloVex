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
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.pointerInput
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
            Region(bounds.left.toInt(), bounds.top.toInt(), bounds.right.toInt() + 1, bounds.bottom.toInt() + 1)
        )
        r
    }
}

private fun poly(vararg pts: Pair<Float, Float>): AndroidPath = AndroidPath().apply {
    moveTo(pts[0].first, pts[0].second)
    for (i in 1 until pts.size) lineTo(pts[i].first, pts[i].second)
    close()
}

private fun oval(cx: Float, cy: Float, rx: Float, ry: Float): AndroidPath = AndroidPath().apply {
    addOval(cx - rx, cy - ry, cx + rx, cy + ry, AndroidPath.Direction.CW)
}

private fun mirror(points: List<Pair<Float, Float>>): List<Pair<Float, Float>> =
    points.map { (VIEW_W - it.first) to it.second }

private fun bothSides(id: String, leftPoints: List<Pair<Float, Float>>): List<MuscleRegionShape> = listOf(
    MuscleRegionShape(id, poly(*leftPoints.toTypedArray())),
    MuscleRegionShape(id, poly(*mirror(leftPoints).toTypedArray()))
)

private fun buildHeadAndTorsoSilhouette(): List<AndroidPath> = listOf(
    oval(100f, 32f, 18f, 22f), // head
    poly(89f to 52f, 111f to 52f, 116f to 68f, 84f to 68f), // neck
    // torso + shoulders + hips outline
    poly(
        52f to 74f, 148f to 74f,
        156f to 108f, 140f to 122f,
        135f to 198f, 142f to 228f,
        100f to 236f,
        58f to 228f, 65f to 198f,
        60f to 122f, 44f to 108f
    ),
    // left arm outline
    poly(46f to 84f, 56f to 114f, 42f to 170f, 32f to 218f, 20f to 214f, 26f to 162f, 34f to 106f),
    // right arm outline
    poly(154f to 84f, 144f to 114f, 158f to 170f, 168f to 218f, 180f to 214f, 174f to 162f, 166f to 106f),
    // left leg outline
    poly(62f to 224f, 97f to 232f, 94f to 316f, 88f to 402f, 70f to 402f, 63f to 318f, 58f to 256f),
    // right leg outline
    poly(138f to 224f, 103f to 232f, 106f to 316f, 112f to 402f, 130f to 402f, 137f to 318f, 142f to 256f)
)

private fun buildFrontMuscles(): List<MuscleRegionShape> = buildList {
    // Pectorals
    addAll(bothSides("chest", listOf(66f to 82f, 98f to 86f, 97f to 120f, 68f to 118f, 60f to 98f)))
    // Front Delts
    addAll(bothSides("front_delts", listOf(52f to 76f, 66f to 82f, 61f to 106f, 48f to 100f)))
    // Side Delts
    addAll(bothSides("side_delts", listOf(42f to 82f, 52f to 76f, 48f to 106f, 38f to 102f)))
    // Biceps
    addAll(bothSides("biceps", listOf(44f to 114f, 57f to 118f, 49f to 160f, 36f to 156f)))
    // Forearms
    addAll(bothSides("forearms", listOf(34f to 164f, 46f to 166f, 35f to 212f, 24f to 208f)))
    // Abs (upper + lower cohesive block)
    add(MuscleRegionShape("abs", poly(76f to 124f, 124f to 124f, 120f to 198f, 100f to 208f, 80f to 198f)))
    // Quads
    addAll(bothSides("quads", listOf(62f to 228f, 96f to 234f, 92f to 312f, 67f to 312f, 60f to 260f)))
    // Calves (front tibia/calf hint)
    addAll(bothSides("calves", listOf(66f to 326f, 90f to 326f, 86f to 386f, 71f to 386f)))
}

private fun buildBackMuscles(): List<MuscleRegionShape> = buildList {
    // Traps
    add(MuscleRegionShape("traps", poly(84f to 62f, 116f to 62f, 134f to 84f, 100f to 116f, 66f to 84f)))
    // Rear Delts
    addAll(bothSides("rear_delts", listOf(44f to 78f, 64f to 82f, 59f to 108f, 40f to 102f)))
    // Lats
    addAll(bothSides("lats", listOf(61f to 112f, 86f to 126f, 82f to 176f, 67f to 170f, 58f to 132f)))
    // Mid back
    add(MuscleRegionShape("mid_back", poly(82f to 106f, 118f to 106f, 115f to 156f, 85f to 156f)))
    // Lower back
    add(MuscleRegionShape("lower_back", poly(80f to 160f, 120f to 160f, 118f to 196f, 82f to 196f)))
    // Triceps
    addAll(bothSides("triceps", listOf(41f to 112f, 56f to 118f, 48f to 162f, 34f to 156f)))
    // Forearms (back)
    addAll(bothSides("forearms", listOf(33f to 166f, 45f to 168f, 34f to 212f, 23f to 208f)))
    // Glutes
    addAll(bothSides("glutes", listOf(63f to 200f, 99f to 200f, 98f to 242f, 62f to 238f)))
    // Hamstrings
    addAll(bothSides("hamstrings", listOf(64f to 244f, 96f to 244f, 92f to 312f, 68f to 312f)))
    // Calves
    addAll(bothSides("calves", listOf(66f to 322f, 92f to 322f, 87f to 386f, 70f to 386f)))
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
                modifier = Modifier.fillMaxWidth(0.58f).aspectRatio(VIEW_W / VIEW_H)
            )
            BodyViewMode.BACK -> SingleBodyCanvas(
                label = "СЗАДИ",
                silhouette = silhouette,
                shapes = backShapes,
                intensities = intensities,
                selectedMuscleId = selectedMuscleId,
                highlightedMuscleIds = highlightedMuscleIds,
                onMuscleClick = onMuscleClick,
                modifier = Modifier.fillMaxWidth(0.58f).aspectRatio(VIEW_W / VIEW_H)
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
                modifier = Modifier.padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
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
        Text(text = label, color = KiloColors.TextMuted, fontSize = 10.sp, modifier = Modifier.padding(bottom = 2.dp))
        Canvas(
            modifier = Modifier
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
                                // Prefer exact region hit; fall back to nearest centroid within small radius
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
                    // Silhouette base
                    for (p in silhouette) {
                        val cp = p.asComposePath()
                        drawPath(cp, color = KiloColors.BodySilhouette)
                        drawPath(cp, color = KiloColors.MuscleOutline.copy(alpha = 0.45f), style = Stroke(width = 1.6f))
                    }
                    // Muscle regions
                    for (shape in shapes) {
                        val cp = shape.path.asComposePath()
                        val isSelected = shape.muscleId == selectedMuscleId || shape.muscleId in highlightedMuscleIds
                        val intensity = intensities[shape.muscleId] ?: MuscleIntensity.NONE
                        val baseColor = muscleIntensityColor(intensity)
                        val fillColor = when {
                            isSelected && intensity == MuscleIntensity.NONE -> KiloColors.Crimson.copy(alpha = 0.45f)
                            else -> baseColor
                        }
                        drawPath(cp, color = fillColor)
                        drawPath(
                            cp,
                            color = if (isSelected) Color.White else KiloColors.AmoledBlack.copy(alpha = 0.85f),
                            style = Stroke(width = if (isSelected) 2.4f else 1.2f)
                        )
                    }
                }
            }
        }
    }
}
