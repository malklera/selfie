package ar.mimbi.selfie.util

import ar.mimbi.selfie.BuildConfig

object AppVersion {

    fun getVersionText(
        gitTag: String = BuildConfig.GIT_TAG,
        gitCommit: String = BuildConfig.GIT_COMMIT
    ): String {
        return if (gitTag.isNotEmpty()) {
            gitTag
        } else {
            gitCommit
        }
    }

    fun getSoftwareMetadata(
        gitTag: String = BuildConfig.GIT_TAG,
        gitCommit: String = BuildConfig.GIT_COMMIT
    ): String {
        val versionText = getVersionText(gitTag, gitCommit)
        return if (versionText.isNotEmpty()) {
            "Selfie by Malklera $versionText"
        } else {
            "Selfie by Malklera"
        }
    }
}
