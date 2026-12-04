package ar.mimbi.selfie.ui.icons

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class AppIconsTest {

    @Test
    fun testAllIconsAreAvailableAndValid() {
        val icons = listOf(
            AppIcons.ArrowBack,
            AppIcons.Add,
            AppIcons.CheckCircle,
            AppIcons.Delete,
            AppIcons.Info,
            AppIcons.MoreVert,
            AppIcons.Print,
            AppIcons.Refresh,
            AppIcons.Settings,
            AppIcons.Check,
            AppIcons.Close,
            AppIcons.Save,
            AppIcons.ContentCopy,
        )

        assertEquals(13, icons.size)
        icons.forEach { icon ->
            assertNotNull(icon)
            assertEquals(24.0f, icon.viewportWidth, 0.01f)
            assertEquals(24.0f, icon.viewportHeight, 0.01f)
        }
    }
}
