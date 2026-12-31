package ar.mimbi.selfie.data

import android.content.Context
import android.os.Environment
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

val Context.dataStore: DataStore<Preferences> by preferencesDataStore(
    name = "settings",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() }
)

class ConfigDataStore(
    private val dataStore: DataStore<Preferences>
) {
    constructor(context: Context) : this(context.dataStore)

    companion object {
        val FRONT_PATH: Preferences.Key<String> = stringPreferencesKey("portada_path")
        val CAPTURE_BOX_PATH: Preferences.Key<String> = stringPreferencesKey("capture_box_path")
        val COUNTDOWN_SECONDS: Preferences.Key<Int> = intPreferencesKey("countdown_seconds")
        val DESTINATION_PATH: Preferences.Key<String> = stringPreferencesKey("destination_path")
        val PICTURE_RESOLUTION: Preferences.Key<String> = stringPreferencesKey("picture_resolution")
        val PREVIEW_FIT: Preferences.Key<String> = stringPreferencesKey("preview_fit")
        val FIXED_ASPECT: Preferences.Key<String> = stringPreferencesKey("fixed_aspect")
        val DECORATION_FIT: Preferences.Key<String> = stringPreferencesKey("decoration_fit")
        val COVER_FIT: Preferences.Key<String> = stringPreferencesKey("cover_fit")
        val APP_ORIENTATION: Preferences.Key<String> = stringPreferencesKey("app_orientation")
        val CAMERA_FACING: Preferences.Key<String> = stringPreferencesKey("camera_facing")
        val SHOW_CAMERA_SWITCH_BUTTON: Preferences.Key<Boolean> = booleanPreferencesKey("show_camera_switch_button")
        val SHOW_PRINT_BUTTON: Preferences.Key<Boolean> = booleanPreferencesKey("show_print_button")
        val MAX_PRINT_COUNT: Preferences.Key<Int> = intPreferencesKey("max_print_count")
        val PRINT_REQ: Preferences.Key<Int> = intPreferencesKey("print_count")
        val ALLOW_MULTIPLE_COPIES: Preferences.Key<Boolean> = booleanPreferencesKey("allow_multiple_copies")
        val AUTO_RETURN_TO_WELCOME: Preferences.Key<Boolean> = booleanPreferencesKey("auto_return_to_welcome")
        val AUTO_RETURN_SECONDS: Preferences.Key<Int> = intPreferencesKey("auto_return_seconds")
        val ACTIVE_TEMPLATE_ID: Preferences.Key<Int> = intPreferencesKey("active_template_id")
        val IS_PASSWORD_PROTECTED: Preferences.Key<Boolean> = booleanPreferencesKey("is_password_protected")
        val PASSWORD_HASH: Preferences.Key<String> = stringPreferencesKey("password_hash")
        val PASSWORD_SALT: Preferences.Key<String> = stringPreferencesKey("password_salt")
        val APP_LANGUAGE: Preferences.Key<String> = stringPreferencesKey("app_language")
    }

    val activeTemplateIdFlow: Flow<Int?> = dataStore.data
        .map { preferences -> preferences[ACTIVE_TEMPLATE_ID] }

    suspend fun getActiveTemplateId(): Int? {
        return dataStore.data.first()[ACTIVE_TEMPLATE_ID]
    }

    suspend fun setActiveTemplateId(templateId: Int) {
        dataStore.edit { preferences ->
            preferences[ACTIVE_TEMPLATE_ID] = templateId
        }
    }

    val appConfigFlow: Flow<AppConfig> = dataStore.data
        .map { preferences ->
            val previewFitStr = preferences[PREVIEW_FIT]
            val previewFit = previewFitStr?.let {
                runCatching { PreviewFit.valueOf(it) }.getOrNull()
            } ?: PreviewFit.FILL

            val fixedAspectStr = preferences[FIXED_ASPECT]
            val fixedAspect = fixedAspectStr?.let {
                runCatching { FixedAspect.valueOf(it) }.getOrNull()
            } ?: AppConfig.DEFAULT_FIXED_ASPECT

            val decorationFitStr = preferences[DECORATION_FIT]
            val decorationFit = decorationFitStr?.let {
                runCatching { DecorationFit.valueOf(it) }.getOrNull()
            } ?: DecorationFit.STRETCH

            val coverFitStr = preferences[COVER_FIT]
            val coverFit = coverFitStr?.let {
                runCatching { CoverFit.valueOf(it) }.getOrNull()
            } ?: CoverFit.STRETCH

            val appOrientationStr = preferences[APP_ORIENTATION]
            val appOrientation = appOrientationStr?.let {
                runCatching { AppOrientation.valueOf(it) }.getOrNull()
            } ?: AppOrientation.PORTRAIT

            val cameraFacingStr = preferences[CAMERA_FACING]
            val cameraFacing = cameraFacingStr?.let {
                runCatching { CameraFacing.valueOf(it) }.getOrNull()
            } ?: CameraFacing.FRONT

            val appLanguageStr = runCatching { preferences[APP_LANGUAGE] }.getOrNull()
            val appLanguage = if (appLanguageStr != null) {
                AppLanguage.fromCode(appLanguageStr)
            } else {
                AppLanguage.getDefault()
            }

            AppConfig(
                frontPath = preferences[FRONT_PATH],
                captureBoxPath = preferences[CAPTURE_BOX_PATH],
                countdownSeconds = preferences[COUNTDOWN_SECONDS] ?: 3,
                destinationPath = preferences[DESTINATION_PATH] ?: (Environment.DIRECTORY_PICTURES + "/selfie"),
                inputResolution = preferences[PICTURE_RESOLUTION],
                previewFit = previewFit,
                fixedAspect = fixedAspect,
                decorationFit = decorationFit,
                coverFit = coverFit,
                appOrientation = appOrientation,
                cameraFacing = cameraFacing,
                showCameraSwitchButton = preferences[SHOW_CAMERA_SWITCH_BUTTON] ?: false,
                showPrintButton = preferences[SHOW_PRINT_BUTTON] ?: false,
                maxPrintCount = preferences[MAX_PRINT_COUNT] ?: 0,
                printReq = preferences[PRINT_REQ] ?: 0,
                allowMultipleCopies = preferences[ALLOW_MULTIPLE_COPIES] ?: true,
                autoReturnToWelcome = preferences[AUTO_RETURN_TO_WELCOME] ?: false,
                autoReturnSeconds = preferences[AUTO_RETURN_SECONDS] ?: 10,
                isPasswordProtected = (preferences[IS_PASSWORD_PROTECTED] ?: false) && !preferences[PASSWORD_HASH].isNullOrEmpty(),
                passwordHash = preferences[PASSWORD_HASH],
                passwordSalt = preferences[PASSWORD_SALT],
                appLanguage = appLanguage
            )
        }
        .catch {
            emit(AppConfig())
        }

    suspend fun saveConfig(config: AppConfig) {
        dataStore.edit { preferences ->
            if (config.frontPath != null) {
                preferences[FRONT_PATH] = config.frontPath
            } else {
                preferences.remove(FRONT_PATH)
            }
            if (config.captureBoxPath != null) {
                preferences[CAPTURE_BOX_PATH] = config.captureBoxPath
            } else {
                preferences.remove(CAPTURE_BOX_PATH)
            }
            preferences[COUNTDOWN_SECONDS] = config.countdownSeconds
            preferences[DESTINATION_PATH] = config.destinationPath
            if (config.inputResolution != null) {
                preferences[PICTURE_RESOLUTION] = config.inputResolution
            } else {
                preferences.remove(PICTURE_RESOLUTION)
            }
            preferences[PREVIEW_FIT] = config.previewFit.name
            preferences[FIXED_ASPECT] = config.fixedAspect.name
            preferences[DECORATION_FIT] = config.decorationFit.name
            preferences[COVER_FIT] = config.coverFit.name
            preferences[APP_ORIENTATION] = config.appOrientation.name
            preferences[CAMERA_FACING] = config.cameraFacing.name
            preferences[SHOW_CAMERA_SWITCH_BUTTON] = config.showCameraSwitchButton
            preferences[SHOW_PRINT_BUTTON] = config.showPrintButton
            preferences[MAX_PRINT_COUNT] = config.maxPrintCount
            preferences[PRINT_REQ] = config.printReq
            preferences[ALLOW_MULTIPLE_COPIES] = config.allowMultipleCopies
            preferences[AUTO_RETURN_TO_WELCOME] = config.autoReturnToWelcome
            preferences[AUTO_RETURN_SECONDS] = config.autoReturnSeconds
            preferences[IS_PASSWORD_PROTECTED] = config.isPasswordProtected && !config.passwordHash.isNullOrEmpty()
            if (config.passwordHash != null) {
                preferences[PASSWORD_HASH] = config.passwordHash
            } else {
                preferences.remove(PASSWORD_HASH)
            }
            if (config.passwordSalt != null) {
                preferences[PASSWORD_SALT] = config.passwordSalt
            } else {
                preferences.remove(PASSWORD_SALT)
            }
            preferences[APP_LANGUAGE] = config.appLanguage.code
        }
    }

    suspend fun incrementPrintReq(copies: Int) {
        dataStore.edit { preferences ->
            val current = preferences[PRINT_REQ] ?: 0
            preferences[PRINT_REQ] = current + copies
        }
    }
}
