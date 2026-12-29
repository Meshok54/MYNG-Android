package ru.vlsu.myng.mobile

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

private val starColor = Color(0xFFFFCC70)

@Composable
internal fun RatingStars(rating: Double, count: Int? = null) {
    val steps = (rating.coerceIn(0.0, 5.0) * 2).roundToInt()
    val announcement = when {
        count == 0 -> "Нет оценок"
        count != null -> "Оценка %.1f из 5. Отзывов: %d".format(rating, count)
        else -> "Оценка ${rating.toInt()} из 5"
    }
    Row(Modifier.clearAndSetSemantics { contentDescription = announcement },
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        repeat(5) { index ->
            val fill = steps - index * 2
            val icon = when {
                fill >= 2 -> R.drawable.myng_star
                fill == 1 -> R.drawable.myng_star_half
                else -> R.drawable.myng_star_border
            }
            Icon(painterResource(icon), null, Modifier.size(16.dp),
                tint = if (fill > 0) starColor else MaterialTheme.colorScheme.onSurfaceVariant)
        }
        count?.let { Text("($it)", style = MaterialTheme.typography.labelMedium) }
    }
}

@Composable
internal fun StarPicker(rating: Int, enabled: Boolean, onSelect: (Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        for (value in 1..5) {
            val filled = value <= rating
            IconButton(onClick = { onSelect(value) }, enabled = enabled, modifier = Modifier.weight(1f)) {
                Icon(
                    painterResource(if (filled) R.drawable.myng_star else R.drawable.myng_star_border),
                    contentDescription = "Оценить на $value из 5",
                    tint = if (filled) starColor else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
internal fun GameCounters(views: Int, launches: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Counter(R.drawable.catalog_horror, "Просмотры", views)
        Counter(R.drawable.myng_launch, "Запуски", launches)
    }
}

@Composable
private fun Counter(icon: Int, label: String, value: Int) {
    Row(Modifier.clearAndSetSemantics { contentDescription = "$label: $value" },
        horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(icon), null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value.toString(), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
internal fun RoleIcon(role: String, description: String? = null) {
    val icon = when (role) {
        "user" -> R.drawable.myng_role_user
        "dev" -> R.drawable.myng_role_developer
        "mod" -> R.drawable.myng_role_moderator
        "admin" -> R.drawable.myng_role_admin
        else -> return
    }
    Icon(painterResource(icon), description, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
}
