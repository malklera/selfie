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
    var appOrientation: AppOrientation by mutableStateOf(this.initialConfig.appOrientation)
    var showPrintButton: Boolean by mutableStateOf(this.initialConfig.showPrintButton)
    var maxPrintCount: String by mutableStateOf(this.initialConfig.maxPrintCount.toString())
    var printReq: Int by mutableIntStateOf(this.initialConfig.printReq)
    var wasResetToZero: Boolean by mutableStateOf(false)
    var selectedTemplateId: Int by mutableIntStateOf(initialTemplateId)
    var isSaved: Boolean by mutableStateOf(false)

    fun hasChanges(): Boolean {
        if (isSaved) return false
        val finalCountdown = countdownSeconds.toIntOrNull() ?: initialConfig.countdownSeconds
        val finalMaxPrint = maxPrintCount.toIntOrNull() ?: initialConfig.maxPrintCount

        return frontPath != initialConfig.frontPath ||
                captureBoxPath != initialConfig.captureBoxPath ||
                finalCountdown != initialConfig.countdownSeconds ||
                countdownSeconds != initialConfig.countdownSeconds.toString() ||
                destinationPath != initialConfig.destinationPath ||
                pictureResolution != initialPictureResolution ||
                previewFit != initialConfig.previewFit ||
                fixedAspect != initialConfig.fixedAspect ||
                decorationFit != initialConfig.decorationFit ||
                appOrientation != initialConfig.appOrientation ||
                showPrintButton != initialConfig.showPrintButton ||
                finalMaxPrint != initialConfig.maxPrintCount ||
                maxPrintCount != initialConfig.maxPrintCount.toString() ||
                printReq != initialConfig.printReq ||
                selectedTemplateId != initialTemplateId
    }

    fun toAppConfig(): AppConfig {
        val finalSeconds = countdownSeconds.toIntOrNull() ?: 3
        val finalMaxPrintCount = maxPrintCount.toIntOrNull() ?: 0
        return AppConfig(
            frontPath = frontPath,
            captureBoxPath = captureBoxPath,
            countdownSeconds = finalSeconds,
            destinationPath = destinationPath,
            inputResolution = pictureResolution,
            previewFit = previewFit,
            fixedAspect = fixedAspect,
            decorationFit = decorationFit,
            appOrientation = appOrientation,
            showPrintButton = showPrintButton,
            maxPrintCount = finalMaxPrintCount,
            printReq = printReq
        )
    }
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
            // Keep image paths in sync with the saved configuration unless the
            // user already edited them in this session. Without this, a session
            // created from an older config (for example while a save is still
            // in progress) can overwrite freshly saved cover/border images.
            if (sess.frontPath == sess.initialConfig.frontPath && sess.initialConfig.frontPath != cfg.frontPath) {
                sess.frontPath = cfg.frontPath
                sess.initialConfig = sess.initialConfig.copy(frontPath = cfg.frontPath)
            }
            if (sess.captureBoxPath == sess.initialConfig.captureBoxPath && sess.initialConfig.captureBoxPath != cfg.captureBoxPath) {
                sess.captureBoxPath = cfg.captureBoxPath
                sess.initialConfig = sess.initialConfig.copy(captureBoxPath = cfg.captureBoxPath)
            }
            if (!sess.wasResetToZero) {
                sess.printReq = cfg.printReq
                sess.initialConfig = sess.initialConfig.copy(printReq = cfg.printReq)
            }
            if (sess.showPrintButton == sess.initialConfig.showPrintButton && sess.initialConfig.showPrintButton != cfg.showPrintButton) {
                sess.showPrintButton = cfg.showPrintButton
                sess.initialConfig = sess.initialConfig.copy(showPrintButton = cfg.showPrintButton)
            }
            if (sess.selectedTemplateId == sess.initialTemplateId && sess.initialTemplateId != templateId) {
                sess.initialTemplateId = templateId
                sess.selectedTemplateId = templateId
            }
        }
        return sess
    }
}
