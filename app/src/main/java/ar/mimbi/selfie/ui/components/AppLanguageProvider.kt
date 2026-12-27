package ar.mimbi.selfie.ui.components

import android.content.res.Configuration
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ProvidedValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import ar.mimbi.selfie.data.AppLanguage
import ar.mimbi.selfie.findActivity
import java.util.Locale

@Suppress("AppBundleLocaleChanges")
@Composable
fun AppLanguageProvider(
    appLanguage: AppLanguage,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val currentConfiguration = LocalConfiguration.current
    val activityResultRegistryOwner = LocalActivityResultRegistryOwner.current
        ?: (context as? ActivityResultRegistryOwner)
        ?: (context.findActivity() as? ActivityResultRegistryOwner)

    val localizedContextAndConfig = remember(context, currentConfiguration, appLanguage) {
        val locale = Locale.forLanguageTag(appLanguage.code)
        Locale.setDefault(locale)

        val config = Configuration(currentConfiguration)
        config.setLocale(locale)

        val localizedContext = context.createConfigurationContext(config)
        Pair(localizedContext, config)
    }

    val providers = mutableListOf<ProvidedValue<*>>(
        LocalContext provides localizedContextAndConfig.first,
        LocalConfiguration provides localizedContextAndConfig.second,
    )
    if (activityResultRegistryOwner != null) {
        providers.add(LocalActivityResultRegistryOwner provides activityResultRegistryOwner)
    }

    CompositionLocalProvider(
        *providers.toTypedArray(),
        content = content,
    )
}
