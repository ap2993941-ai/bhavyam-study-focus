package com.bhavyam.assistant.avie

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

enum class AdaptiveCardKind(val badge: String) {
    PERSON("Person"),
    PRODUCT("Product"),
    SPONSOR("Sponsor"),
    CHANNEL("Channel"),
    SCHEDULE("Timeline"),
    COMPARISON("Compare"),
    CODE("Code")
}

/**
 * Section 17: Validated component schema for adaptive contextual visuals.
 * Strictly typed data only — never executes arbitrary model-generated HTML or scripts.
 */
data class AdaptiveVisualCardData(
    val kind: AdaptiveCardKind,
    val title: String,
    val subtitle: String,
    val facts: List<Pair<String, String>>,
    val sourceAttribution: String
)

@Composable
fun AdaptiveVisualCard(data: AdaptiveVisualCardData, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = BhavyamColors.SurfaceElevated),
        border = BorderStroke(1.dp, BhavyamColors.Border),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(data.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Surface(color = BhavyamColors.CyanSoft, shape = RoundedCornerShape(8.dp)) {
                    Text(
                        data.kind.badge,
                        style = MaterialTheme.typography.labelMedium,
                        color = BhavyamColors.Cyan,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
            if (data.subtitle.isNotBlank()) {
                Text(data.subtitle, style = MaterialTheme.typography.bodySmall)
            }
            data.facts.forEach { (k, v) ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(k, style = MaterialTheme.typography.bodySmall)
                    Text(v, style = MaterialTheme.typography.bodySmall, color = BhavyamColors.IceWhite)
                }
            }
            Text(
                "Source: ${data.sourceAttribution}",
                style = MaterialTheme.typography.bodySmall,
                color = BhavyamColors.Muted
            )
        }
    }
}
