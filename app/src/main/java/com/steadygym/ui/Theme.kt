package com.steadygym.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val Light = lightColorScheme(
    primary = Color(0xFF225749), onPrimary = Color.White,
    primaryContainer = Color(0xFFDDEBC4), onPrimaryContainer = Color(0xFF203A21),
    secondary = Color(0xFF61735C), secondaryContainer = Color(0xFFE6EDDE),
    background = Color(0xFFF7F8F2), surface = Color(0xFFF7F8F2),
    surfaceContainer = Color(0xFFEEF0E8), surfaceContainerLow = Color.White,
    surfaceContainerHigh = Color(0xFFE7EAE0), onSurface = Color(0xFF202823),
    onSurfaceVariant = Color(0xFF5C655E), outlineVariant = Color(0xFFD8DFD2)
)
private val Dark = darkColorScheme(primary = Color(0xFFA9D3BC), primaryContainer = Color(0xFF254D40),
    secondaryContainer = Color(0xFF344536), background = Color(0xFF121A16), surface = Color(0xFF121A16),
    surfaceContainerLow = Color(0xFF1B251F), surfaceContainer = Color(0xFF253027), onSurface = Color(0xFFE3EBE0))

@Composable fun GymTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light,
        shapes = Shapes(small = RoundedCornerShape(12.dp), medium = RoundedCornerShape(20.dp), large = RoundedCornerShape(28.dp)), content = content)
}

@Composable fun PageTitle(eyebrow: String, title: String, subtitle: String? = null) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(eyebrow.uppercase(), style = MaterialTheme.typography.labelMedium, letterSpacing = 2.sp, color = MaterialTheme.colorScheme.primary)
        Text(title, style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
        if (!subtitle.isNullOrBlank()) Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
@Composable fun SectionTitle(title: String) { Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold) }
@Composable fun InfoCard(title: String, body: String, modifier: Modifier = Modifier) {
    Card(modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { SectionTitle(title); Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}
fun Double.kg(): String = if (this == toLong().toDouble()) toLong().toString() else String.format(Locale.ROOT, "%.2f", this).trimEnd('0').trimEnd('.')
fun Long.dateLabel(): String = DateTimeFormatter.ofPattern("d MMM yyyy · HH:mm").format(Instant.ofEpochMilli(this).atZone(ZoneId.systemDefault()))
fun String.dayLabel(): String = replaceFirstChar { it.titlecase() }
