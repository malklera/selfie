package ar.mimbi.selfie.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

class ConfigSessionState(
    initialConfig: AppConfig,
    initialTemplateId: Int,
    defaultResKey: String?
) {
    var initialConfig: AppConfig by mutableStateOf(initialConfig)
    var initialTemplateId: Int by mutableIntStateOf(initialTemplateId)
    private val initialPictureResolution: String? = this.initialConfig.inputResolution ?: defaultResKey

    // ConfigurationScreen state
    var frontPath: String? by mutableStateOf(this.initialConfig.frontPath)
    var captureBoxPath: String? by mutableStateOf(this.initialConfig.captureBoxPath)
    var countdownSeconds: String by mutableStateOf(this.initialConfig.countdownSeconds.toString())
    var destinationPath: String by mutableStateOf(this.initialConfig.destinationPath)
    var pictureResolution: String? by mutableStateOf(this.initialPictureResolution)
    var previewFit: PreviewFit by mutableStateOf(this.initialConfig.previewFit)
    var fixedAspect: FixedAspect by mutableStateOf(this.initialConfig.fixedAspect)
    var decorationFit: DecorationFit by mutableStateOf(this.initialConfig.decorationFit)
    var coverFit: CoverFit by mutableStateOf(this.initialConfig.coverFit)
    var appOrientation: AppOrientation by mutableStateOf(this.initialConfig.appOrientation)
    var cameraFacing: CameraFacing by mutableStateOf(this.initialConfig.cameraFacing)
    var showCameraSwitchButton: Boolean by mutableStateOf(this.initialConfig.showCameraSwitchButton)
    var showPrintButton: Boolean by mutableStateOf(this.initialConfig.showPrintButton)
    var maxPrintCount: String by mutableStateOf(this.initialConfig.maxPrintCount.toString())
    var printReq: Int by mutableIntStateOf(this.initialConfig.printReq)
    var allowMultipleCopies: Boolean by mutableStateOf(this.initialConfig.allowMultipleCopies)
    var autoReturnToWelcome: Boolean by mutableStateOf(this.initialConfig.autoReturnToWelcome)
    var autoReturnSeconds: String by mutableStateOf(this.initialConfig.autoReturnSeconds.toString())
    var isPasswordProtected: Boolean by mutableStateOf(this.initialConfig.isPasswordProtected)
    var passwordHash: String? by mutableStateOf(this.initialConfig.passwordHash)
    var passwordSalt: String? by mutableStateOf(this.initialConfig.passwordSalt)
    var appLanguage: AppLanguage by mutableStateOf(this.initialConfig.appLanguage)
    var wasResetToZero: Boolean by mutableStateOf(false)
    var selectedTemplateId: Int by mutableIntStateOf(initialTemplateId)
    var isSaved: Boolean by mutableStateOf(false)

    fun hasChanges(): Boolean {
        if (isSaved) return false
        val finalCountdown = parseValidNonNegativeInt(countdownSeconds) ?: initialConfig.countdownSeconds
        val finalMaxPrint = parseValidNonNegativeInt(maxPrintCount) ?: initialConfig.maxPrintCount
        val finalAutoReturnSeconds = parseValidNonNegativeInt(autoReturnSeconds) ?: initialConfig.autoReturnSeconds

        return frontPath != initialConfig.frontPath ||
                captureBoxPath != initialConfig.captureBoxPath ||
                finalCountdown != initialConfig.countdownSeconds ||
                destinationPath != initialConfig.destinationPath ||
                pictureResolution != initialPictureResolution ||
                previewFit != initialConfig.previewFit ||
                fixedAspect != initialConfig.fixedAspect ||
                decorationFit != initialConfig.decorationFit ||
                coverFit != initialConfig.coverFit ||
                appOrientation != initialConfig.appOrientation ||
                cameraFacing != initialConfig.cameraFacing ||
                showCameraSwitchButton != initialConfig.showCameraSwitchButton ||
                showPrintButton != initialConfig.showPrintButton ||
                finalMaxPrint != initialConfig.maxPrintCount ||
                printReq != initialConfig.printReq ||
                allowMultipleCopies != initialConfig.allowMultipleCopies ||
                autoReturnToWelcome != initialConfig.autoReturnToWelcome ||
                finalAutoReturnSeconds != initialConfig.autoReturnSeconds ||
                isPasswordProtected != initialConfig.isPasswordProtected ||
                passwordHash != initialConfig.passwordHash ||
                passwordSalt != initialConfig.passwordSalt ||
                appLanguage != initialConfig.appLanguage ||
                selectedTemplateId != initialTemplateId
    }

    fun toAppConfig(): AppConfig {
        if (!isPasswordProtected || passwordHash.isNullOrEmpty()) {
            isPasswordProtected = false
            passwordHash = null
            passwordSalt = null
        }
        val finalSeconds = parseValidNonNegativeInt(countdownSeconds) ?: initialConfig.countdownSeconds
        val finalMaxPrintCount = parseValidNonNegativeInt(maxPrintCount) ?: initialConfig.maxPrintCount
        val finalAutoReturnSeconds = parseValidNonNegativeInt(autoReturnSeconds) ?: initialConfig.autoReturnSeconds
        return AppConfig(
            frontPath = frontPath,
            captureBoxPath = captureBoxPath,
            countdownSeconds = finalSeconds,
            destinationPath = destinationPath,
            inputResolution = pictureResolution,
            previewFit = previewFit,
            fixedAspect = fixedAspect,
            decorationFit = decorationFit,
            coverFit = coverFit,
            appOrientation = appOrientation,
            cameraFacing = cameraFacing,
            showCameraSwitchButton = showCameraSwitchButton,
            showPrintButton = showPrintButton,
            maxPrintCount = finalMaxPrintCount,
            printReq = printReq,
            allowMultipleCopies = allowMultipleCopies,
            autoReturnToWelcome = autoReturnToWelcome,
            autoReturnSeconds = finalAutoReturnSeconds,
            isPasswordProtected = isPasswordProtected,
            passwordHash = passwordHash,
            passwordSalt = passwordSalt,
            appLanguage = appLanguage
        )
    }
}

private fun parseValidNonNegativeInt(input: String): Int? {
    val parsed = input.toIntOrNull() ?: return null
    return if (parsed >= 0) parsed else null
}

object ConfigSessionManager {
    var configSession: ConfigSessionState? = null

    fun resetForTesting() {
        configSession = null
    }

    fun getOrCreateSession(cfg: AppConfig, templateId: Int = 1, defaultResKey: String? = null): ConfigSessionState {
        var sess = configSession
        if ((sess == null) || sess.isSaved) {
            sess = ConfigSessionState(cfg, templateId, defaultResKey)
            configSession = sess
        } else {
            // Keep fields in sync with the saved configuration unless the
            // user already edited them in this session. Without this, a session
            // created from an older config (for example while a save is still
            // in progress) can overwrite freshly saved settings.
            if (sess.frontPath == sess.initialConfig.frontPath && sess.initialConfig.frontPath != cfg.frontPath) {
                sess.frontPath = cfg.frontPath
            }
            if (sess.captureBoxPath == sess.initialConfig.captureBoxPath && sess.initialConfig.captureBoxPath != cfg.captureBoxPath) {
                sess.captureBoxPath = cfg.captureBoxPath
            }
            if (parseValidNonNegativeInt(sess.countdownSeconds) == sess.initialConfig.countdownSeconds && sess.initialConfig.countdownSeconds != cfg.countdownSeconds) {
                sess.countdownSeconds = cfg.countdownSeconds.toString()
            }
            if (sess.destinationPath == sess.initialConfig.destinationPath && sess.initialConfig.destinationPath != cfg.destinationPath) {
                sess.destinationPath = cfg.destinationPath
            }
            val oldResKey = sess.initialConfig.inputResolution ?: defaultResKey
            val newResKey = cfg.inputResolution ?: defaultResKey
            if (sess.pictureResolution == oldResKey && oldResKey != newResKey) {
                sess.pictureResolution = newResKey
            }
            if (sess.previewFit == sess.initialConfig.previewFit && sess.initialConfig.previewFit != cfg.previewFit) {
                sess.previewFit = cfg.previewFit
            }
            if (sess.fixedAspect == sess.initialConfig.fixedAspect && sess.initialConfig.fixedAspect != cfg.fixedAspect) {
                sess.fixedAspect = cfg.fixedAspect
            }
            if (sess.decorationFit == sess.initialConfig.decorationFit && sess.initialConfig.decorationFit != cfg.decorationFit) {
                sess.decorationFit = cfg.decorationFit
            }
            if (sess.coverFit == sess.initialConfig.coverFit && sess.initialConfig.coverFit != cfg.coverFit) {
                sess.coverFit = cfg.coverFit
            }
            if (sess.appOrientation == sess.initialConfig.appOrientation && sess.initialConfig.appOrientation != cfg.appOrientation) {
                sess.appOrientation = cfg.appOrientation
            }
            if (sess.cameraFacing == sess.initialConfig.cameraFacing && sess.initialConfig.cameraFacing != cfg.cameraFacing) {
                sess.cameraFacing = cfg.cameraFacing
            }
            if (sess.showCameraSwitchButton == sess.initialConfig.showCameraSwitchButton && sess.initialConfig.showCameraSwitchButton != cfg.showCameraSwitchButton) {
                sess.showCameraSwitchButton = cfg.showCameraSwitchButton
            }
            if (sess.showPrintButton == sess.initialConfig.showPrintButton && sess.initialConfig.showPrintButton != cfg.showPrintButton) {
                sess.showPrintButton = cfg.showPrintButton
            }
            if (parseValidNonNegativeInt(sess.maxPrintCount) == sess.initialConfig.maxPrintCount && sess.initialConfig.maxPrintCount != cfg.maxPrintCount) {
                sess.maxPrintCount = cfg.maxPrintCount.toString()
            }
            if (!sess.wasResetToZero && sess.initialConfig.printReq != cfg.printReq) {
                sess.printReq = cfg.printReq
            }
            if (sess.allowMultipleCopies == sess.initialConfig.allowMultipleCopies && sess.initialConfig.allowMultipleCopies != cfg.allowMultipleCopies) {
                sess.allowMultipleCopies = cfg.allowMultipleCopies
            }
            if (sess.autoReturnToWelcome == sess.initialConfig.autoReturnToWelcome && sess.initialConfig.autoReturnToWelcome != cfg.autoReturnToWelcome) {
                sess.autoReturnToWelcome = cfg.autoReturnToWelcome
            }
            if (parseValidNonNegativeInt(sess.autoReturnSeconds) == sess.initialConfig.autoReturnSeconds && sess.initialConfig.autoReturnSeconds != cfg.autoReturnSeconds) {
                sess.autoReturnSeconds = cfg.autoReturnSeconds.toString()
            }
            if (sess.isPasswordProtected == sess.initialConfig.isPasswordProtected && sess.initialConfig.isPasswordProtected != cfg.isPasswordProtected) {
                sess.isPasswordProtected = cfg.isPasswordProtected
            }
            if (sess.passwordHash == sess.initialConfig.passwordHash && sess.initialConfig.passwordHash != cfg.passwordHash) {
                sess.passwordHash = cfg.passwordHash
            }
            if (sess.passwordSalt == sess.initialConfig.passwordSalt && sess.initialConfig.passwordSalt != cfg.passwordSalt) {
                sess.passwordSalt = cfg.passwordSalt
            }
            if (sess.appLanguage == sess.initialConfig.appLanguage && sess.initialConfig.appLanguage != cfg.appLanguage) {
                sess.appLanguage = cfg.appLanguage
            }
            if (sess.selectedTemplateId == sess.initialTemplateId && sess.initialTemplateId != templateId) {
                sess.initialTemplateId = templateId
                sess.selectedTemplateId = templateId
            }
            sess.initialConfig = cfg
        }
        return sess
    }
}
