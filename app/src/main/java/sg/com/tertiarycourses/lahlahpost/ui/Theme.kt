package sg.com.tertiarycourses.lahlahpost.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import sg.com.tertiarycourses.lahlahpost.Network
import sg.com.tertiarycourses.lahlahpost.R

private val Light = lightColorScheme(
    primary = Color(0xFF1D5BF0), onPrimary = Color.White, primaryContainer = Color(0xFFDCE7FF), onPrimaryContainer = Color(0xFF0B2C7A),
    secondaryContainer = Color(0xFFDCE7FF), onSecondaryContainer = Color(0xFF0B2C7A),
    background = Color(0xFFF0F5FF), onBackground = Color(0xFF0C1730), surface = Color(0xFFF0F5FF), onSurface = Color(0xFF0C1730),
    onSurfaceVariant = Color(0xFF4A5876), outline = Color(0xFF7485A8), outlineVariant = Color(0xFFCBD7EE),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color.White, surfaceContainer = Color.White,
    surfaceContainerHigh = Color(0xFFF7FAFF), surfaceContainerHighest = Color(0xFFE6EEFC), error = Color(0xFFB3261E),
)
private val Dark = darkColorScheme(
    primary = Color(0xFF6FA3FF), onPrimary = Color(0xFF041C4F), primaryContainer = Color(0xFF17397F), onPrimaryContainer = Color(0xFFDCE7FF),
    secondaryContainer = Color(0xFF17397F), onSecondaryContainer = Color(0xFFDCE7FF),
    background = Color(0xFF070F22), onBackground = Color(0xFFE8EEFC), surface = Color(0xFF070F22), onSurface = Color(0xFFE8EEFC),
    onSurfaceVariant = Color(0xFFA9B8D6), outline = Color(0xFF7485A8), outlineVariant = Color(0xFF24365E),
    surfaceContainerLowest = Color(0xFF0F1C38), surfaceContainerLow = Color(0xFF0F1C38), surfaceContainer = Color(0xFF0F1C38),
    surfaceContainerHigh = Color(0xFF152546), surfaceContainerHighest = Color(0xFF1C2F57), error = Color(0xFFFFB4AB),
)

@Composable
fun AppTheme(content: @Composable () -> Unit) =
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light) {
        Surface(color = MaterialTheme.colorScheme.background, content = content)
    }

val good @Composable get() = if (isSystemInDarkTheme()) Color(0xFF6FD69B) else Color(0xFF137A43)

@Composable
fun LogoMark(size: Dp) = Box(
    Modifier.size(size).clip(RoundedCornerShape(size * 0.24f)).background(Brush.linearGradient(listOf(Color(0xFF2F6DF6), Color(0xFF1D5BF0), Color(0xFF38BDF8)))),
    contentAlignment = Alignment.Center,
) { Image(painterResource(R.drawable.plane), null, Modifier.size(size * 0.58f)) }

@Composable
fun NetworkIcon(platform: String, size: Dp) {
    Network.of(platform)?.let { Image(painterResource(it.icon), null, Modifier.size(size)) }
}

@Composable
fun Section(title: String? = null, content: @Composable ColumnScope.() -> Unit) =
    Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            title?.let { Text(it, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.semantics { heading() }) }
            content()
        }
    }

@Composable
fun BigButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, busy: Boolean = false) =
    Button(onClick, modifier.fillMaxWidth().heightIn(min = 52.dp), enabled = enabled && !busy, shape = RoundedCornerShape(16.dp)) {
        if (busy) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp) else Text(text, style = MaterialTheme.typography.titleMedium)
    }

@Composable
fun Quiet(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
fun Problem(text: String, modifier: Modifier = Modifier) = Text(text, modifier, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
