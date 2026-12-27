package code_SyS.todo_list.ui.start

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import code_SyS.todo_list.R
import kotlinx.coroutines.delay

/** Сколько стартовый экран держится сам, мс — дальше автопереход на календарь. */
private const val SPLASH_DURATION_MS = 1600L

/**
 * Стартовый экран приложения: логотип (галочка на Muted Rose), название и подпись.
 *
 * Экран показывается один раз за запуск, затем сам вызывает [onFinished].
 * Тап в любую точку пропускает ожидание.
 */
@Composable
fun StartScreen(
    onFinished: () -> Unit,
    durationMillis: Long = SPLASH_DURATION_MS,
) {
    val colors = MaterialTheme.colorScheme
    var started by remember { mutableStateOf(false) }

    // Мягкая «пружина» для логотипа и появление текста — §2 спеки (Motion).
    val logoScale by animateFloatAsState(
        targetValue = if (started) 1f else 0.7f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow,
        ),
        label = "logoScale",
    )
    val haloAlpha by animateFloatAsState(
        targetValue = if (started) 0.45f else 0f,
        animationSpec = tween(durationMillis = 900),
        label = "haloAlpha",
    )
    val contentAlpha by animateFloatAsState(
        targetValue = if (started) 1f else 0f,
        animationSpec = tween(durationMillis = 700, delayMillis = 200),
        label = "contentAlpha",
    )

    LaunchedEffect(Unit) {
        started = true
        delay(durationMillis)
        onFinished()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.surface)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onFinished,
            )
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(contentAlignment = Alignment.Center) {
            // Ореол вокруг логотипа — мягкий вход без резких контрастов.
            Box(
                modifier = Modifier
                    .size(176.dp)
                    .alpha(haloAlpha)
                    .clip(CircleShape)
                    .background(colors.primaryContainer),
            )
            Box(
                modifier = Modifier
                    .size(132.dp)
                    .scale(logoScale)
                    .clip(CircleShape)
                    .background(colors.primary),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    tint = colors.onPrimary,
                    modifier = Modifier.size(64.dp),
                )
            }
        }

        Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.displayLarge,
            color = colors.primary,
            modifier = Modifier
                .padding(top = 28.dp)
                .alpha(contentAlpha),
        )
        Text(
            text = stringResource(R.string.app_tagline),
            style = MaterialTheme.typography.bodyLarge,
            color = colors.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .padding(top = 8.dp)
                .alpha(contentAlpha),
        )
    }
}
