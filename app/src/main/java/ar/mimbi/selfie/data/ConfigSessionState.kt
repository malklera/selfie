package ar.mimbi.selfie.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

class ConfigSessionState(
    val initialConfig: AppConfig,
    val initialTemplateId: Int,
    private val defaultResKey: String?
) {
    // ConfigurationScreen state
    var frontPath: String? by mutableStateOf(initialConfig.frontPath)
    var captureBoxPath: String? by mutableStateOf(initialConfig.captureBoxPath)
    var countdownSeconds: String by mutableStateOf(initialConfig.countdownSeconds.toString())
    var destinationPath: String by mutableStateOf(initialConfig.destinationPath)
    var pictureResolution: String? by mutableStateOf(initialConfig.inputResolution ?: defaultResKey)
    var previewFit: PreviewFit by mutableStateOf(initialConfig.previewFit)
    var fixedAspect: FixedAspect by mutableStateOf(initialConfig.fixedAspect)
    var decorationFit: DecorationFit by mutableStateOf(initialConfig.decorationFit)
    var appOrientation: AppOrientation by mutableStateOf(initialConfig.appOrientation)
    var showPrintButton: Boolean by mutableStateOf(initialConfig.showPrintButton)
    var maxPrintCount: String by mutableStateOf(initialConfig.maxPrintCount.toString())
    var printReq: Int by mutableIntStateOf(initialConfig.printReq)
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
                pictureResolution != (initialConfig.inputResolution ?: defaultResKey) ||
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
            if (!sess.wasResetToZero) {
                sess.printReq = cfg.printReq
            }
            if (sess.showPrintButton == sess.initialConfig.showPrintButton && cfg.showPrintButton != sess.initialConfig.showPrintButton) {
                sess.showPrintButton = cfg.showPrintButton
            }
        }
        return sess
    }
}
