package ar.mimbi.selfie.util

import org.junit.Assert.assertEquals
import org.junit.Test

class AppVersionTest {

    @Test
    fun getVersionText_withGitTag_returnsOnlyTag() {
        val result = AppVersion.getVersionText(gitTag = "v1.2.3", gitCommit = "abc1234")
        assertEquals("v1.2.3", result)
    }

    @Test
    fun getVersionText_withEmptyGitTag_returnsOnlyCommit() {
        val result = AppVersion.getVersionText(gitTag = "", gitCommit = "abc1234")
        assertEquals("abc1234", result)
    }

    @Test
    fun getSoftwareMetadata_formatsCorrectly() {
        val resultWithTag = AppVersion.getSoftwareMetadata(gitTag = "v1.2.3", gitCommit = "abc1234")
        assertEquals("Selfie by Malklera v1.2.3", resultWithTag)

        val resultCommitOnly = AppVersion.getSoftwareMetadata(gitTag = "", gitCommit = "abc1234")
        assertEquals("Selfie by Malklera abc1234", resultCommitOnly)

        val resultEmpty = AppVersion.getSoftwareMetadata(gitTag = "", gitCommit = "")
        assertEquals("Selfie by Malklera", resultEmpty)
    }
}
