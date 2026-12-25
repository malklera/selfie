package ar.mimbi.selfie.ui.components

import androidx.compose.foundation.layout.size
import ar.mimbi.selfie.R
import ar.mimbi.selfie.ui.icons.AppIcons
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds

@Composable
fun SecretSettingsButton(
    onNavigateToConfig: () -> Unit,
    modifier: Modifier = Modifier
) {
    var tapCount by remember { mutableIntStateOf(0) }
    var lastFirstTapTime by remember { mutableLongStateOf(0L) }
    var isCooldown by remember { mutableStateOf(false) }

    LaunchedEffect(lastFirstTapTime) {
        if (lastFirstTapTime > 0) {
            delay(8000.milliseconds)
            tapCount = 0
            lastFirstTapTime = 0
        }
    }

    LaunchedEffect(isCooldown) {
        if (isCooldown) {
            delay(1500.milliseconds)
            isCooldown = false
        }
    }

    IconButton(
        onClick = {
            if (isCooldown) return@IconButton

            if (tapCount == 0) {
                lastFirstTapTime = System.currentTimeMillis()
            }
            tapCount++
            if (tapCount >= 5) {
                isCooldown = true
                tapCount = 0
                lastFirstTapTime = 0
                onNavigateToConfig()
            }
        },
        modifier = modifier
    ) {
        Icon(
            imageVector = AppIcons.Settings,
            contentDescription = stringResource(R.string.secret_settings_content_desc),
            tint = Color.White.copy(alpha = 0.2f),
            modifier = Modifier.size(43.dp)
        )
    }
}
