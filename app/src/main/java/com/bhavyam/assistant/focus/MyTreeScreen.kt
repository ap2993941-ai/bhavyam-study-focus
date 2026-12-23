package com.bhavyam.assistant.focus

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bhavyam.assistant.avie.BhavyamColors

/**
 * Visual My Tree & Focus Forest screen:
 * - Level 1 (Seed) -> Level 2 (Sprout) -> Level 3 (Small Plant) -> Level 4 (Tree) -> Level 5 (Forest)
 * - Healthy vs Wilted tree illustration drawn cleanly in Compose Canvas (zero copied assets)
 * - Persisted forest grid of completed & cancelled (non-strict) focus sessions
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MyTreeScreen() {
    val context = LocalContext.current
    val store = remember { FocusPreferencesStore(context) }
    val version by FocusPreferencesStore.stateVersionFlow.collectAsState()
    val state = remember(version) { store.load() }

    val totalMinutes = state.dailyStats.sumOf { it.focusMinutes }
    val levelInfo = remember(totalMinutes) { FocusBlockEngine.treeLevelForMinutes(totalMinutes) }
    val rank = remember(state.xpPoints) { FocusPlusEngine.rankForXp(state.xpPoints) }
    val healthyCount = state.forestTrees.count { it.state == ForestTreeState.HEALTHY }
    val wiltedCount = state.forestTrees.count { it.state == ForestTreeState.WILTED }
    var previewWilted by remember(state.lastTreeWilted) { mutableStateOf(state.lastTreeWilted) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BhavyamColors.Background)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("My Tree & Focus Forest", style = MaterialTheme.typography.headlineMedium, color = BhavyamColors.IceWhite)
        Text(
            "Level ${levelInfo.level}: ${levelInfo.title} · Rank: ${rank.label} (${state.xpPoints} XP)",
            style = MaterialTheme.typography.bodySmall,
            color = BhavyamColors.Green
        )

        Card(
            colors = CardDefaults.cardColors(containerColor = BhavyamColors.Surface),
            border = BorderStroke(1.dp, if (previewWilted) BhavyamColors.Amber else BhavyamColors.Green.copy(alpha = 0.7f)),
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Canvas(modifier = Modifier.size(190.dp)) {
                    val cx = size.width / 2f
                    val groundY = size.height * 0.84f
                    val trunkColor = if (previewWilted) Color(0xFF785A3D) else Color(0xFF6B4F35)
                    val leafColor = if (previewWilted) Color(0xFFD97706) else Color(0xFF22C55E)
                    val leafLight = if (previewWilted) Color(0xFFB45309) else Color(0xFF4ADE80)

                    // Ground mound
                    drawOval(
                        color = if (previewWilted) Color(0xFF3B2F20) else Color(0xFF143524),
                        topLeft = Offset(cx - 72f, groundY - 12f),
                        size = Size(144f, 28f)
                    )

                    when (levelInfo.level) {
                        1 -> {
                            // Seed
                            drawOval(
                                color = if (previewWilted) Color(0xFF92400E) else Color(0xFF84CC16),
                                topLeft = Offset(cx - 18f, groundY - 30f),
                                size = Size(36f, 26f)
                            )
                        }
                        2 -> {
                            // Sprout
                            drawRect(trunkColor, Offset(cx - 5f, groundY - 62f), Size(10f, 62f))
                            drawOval(leafColor, Offset(cx - 38f, groundY - 76f), Size(38f, 22f))
                            drawOval(leafLight, Offset(cx, groundY - 72f), Size(38f, 22f))
                        }
                        3 -> {
                            // Small Plant
                            val tilt = if (previewWilted) 18f else 0f
                            val trunk = Path().apply {
                                moveTo(cx - 8f, groundY)
                                lineTo(cx + 8f, groundY)
                                lineTo(cx + 5f + tilt, groundY - 96f)
                                lineTo(cx - 5f + tilt, groundY - 96f)
                                close()
                            }
                            drawPath(trunk, trunkColor)
                            drawCircle(leafColor, radius = 34f, center = Offset(cx + tilt, groundY - 110f))
                            drawCircle(leafLight, radius = 24f, center = Offset(cx - 24f + tilt, groundY - 86f))
                            drawCircle(leafLight, radius = 24f, center = Offset(cx + 24f + tilt, groundY - 86f))
                        }
                        4 -> {
                            // Full Tree
                            val tilt = if (previewWilted) 20f else 0f
                            drawRect(trunkColor, Offset(cx - 14f, groundY - 118f), Size(28f, 118f))
                            drawCircle(leafColor, radius = 58f, center = Offset(cx + tilt, groundY - 138f))
                            drawCircle(leafLight, radius = 40f, center = Offset(cx - 42f + tilt, groundY - 110f))
                            drawCircle(leafLight, radius = 40f, center = Offset(cx + 42f + tilt, groundY - 110f))
                        }
                        else -> {
                            // Forest (3 trees)
                            listOf(-58f to 0.72f, 0f to 1.0f, 58f to 0.75f).forEach { (dx, scale) ->
                                val tH = 110f * scale
                                val r = 46f * scale
                                drawRect(trunkColor, Offset(cx + dx - 9f * scale, groundY - tH), Size(18f * scale, tH))
                                drawCircle(leafColor, radius = r, center = Offset(cx + dx, groundY - tH - 12f * scale))
                                drawCircle(leafLight, radius = r * 0.65f, center = Offset(cx + dx - 18f * scale, groundY - tH + 4f))
                            }
                        }
                    }
                }

                Text(
                    if (previewWilted) "Wilted State (non-strict session cancelled)" else "Healthy State (growing with every focus session!)",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (previewWilted) BhavyamColors.Amber else BhavyamColors.Green,
                    fontWeight = FontWeight.Medium
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = !previewWilted, onClick = { previewWilted = false }, label = { Text("Healthy") })
                    FilterChip(selected = previewWilted, onClick = { previewWilted = true }, label = { Text("Wilted") })
                }
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = BhavyamColors.Surface), border = BorderStroke(1.dp, BhavyamColors.Border), shape = RoundedCornerShape(16.dp)) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Level Progression", style = MaterialTheme.typography.titleMedium, color = BhavyamColors.IceWhite)
                    Text("${totalMinutes}m total", style = MaterialTheme.typography.bodySmall, color = BhavyamColors.Cyan)
                }
                LinearProgressIndicator(
                    progress = { levelInfo.progress },
                    color = BhavyamColors.Green,
                    trackColor = BhavyamColors.SurfaceElevated,
                    modifier = Modifier.fillMaxWidth().height(8.dp)
                )
                Text(
                    "L1 Seed (0–59m) · L2 Sprout (60m) · L3 Small Plant (3h) · L4 Tree (7h) · L5 Forest (15h+)",
                    style = MaterialTheme.typography.bodySmall,
                    color = BhavyamColors.Muted
                )
                Text(
                    "Healthy Trees: $healthyCount · Wilted Trees: $wiltedCount",
                    style = MaterialTheme.typography.bodySmall,
                    color = BhavyamColors.IceWhite
                )
            }
        }

        Text("Your Forest (${state.forestTrees.size} sessions)", style = MaterialTheme.typography.titleMedium, color = BhavyamColors.IceWhite)
        if (state.forestTrees.isEmpty()) {
            Text(
                "Complete your first focus session on Home to plant your first healthy tree!",
                style = MaterialTheme.typography.bodySmall,
                color = BhavyamColors.Muted
            )
        } else {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                state.forestTrees.asReversed().take(24).forEach { tree ->
                    val ok = tree.state == ForestTreeState.HEALTHY
                    Card(
                        colors = CardDefaults.cardColors(containerColor = BhavyamColors.Surface),
                        border = BorderStroke(1.dp, if (ok) BhavyamColors.Green.copy(alpha = 0.6f) else BhavyamColors.Amber.copy(alpha = 0.6f)),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Column(Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(if (ok) "● Healthy" else "○ Wilted", fontSize = 11.sp, color = if (ok) BhavyamColors.Green else BhavyamColors.Amber)
                            Text(tree.subject.take(12), style = MaterialTheme.typography.bodySmall, color = BhavyamColors.IceWhite)
                            Text("${tree.minutes}m", fontSize = 10.sp, color = BhavyamColors.Muted)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(14.dp))
    }
}
