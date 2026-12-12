package dev.orestegabo.sequovendor

import dev.orestegabo.sequovendor.feature.settings.AppLanguage
import dev.orestegabo.sequovendor.feature.settings.appText
import dev.orestegabo.sequovendor.ui.catalog.CatalogCameraResult
import dev.orestegabo.sequovendor.ui.catalog.notice
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import sequovendor.shared.generated.resources.Res
import sequovendor.shared.generated.resources.catalog_camera_open_settings
import sequovendor.shared.generated.resources.catalog_camera_permission_denied
import sequovendor.shared.generated.resources.catalog_gallery_remove
import sequovendor.shared.generated.resources.catalog_gallery_set_cover

class CatalogAccessibilityTest {
    @Test
    fun cameraDenialHasDistinctLocalizedRecoveryCopy() {
        val denial = CatalogCameraResult.PermissionDenied.notice()
        assertEquals(Res.string.catalog_camera_permission_denied, denial)
        assertNotEquals(denial, CatalogCameraResult.Cancelled.notice())
        assertNotEquals(denial, CatalogCameraResult.Unavailable.notice())
        assertTrue(appText(requireNotNull(denial), AppLanguage.English).contains("device settings"))
        assertTrue(appText(denial, AppLanguage.French).contains("réglages"))
        assertEquals("Open app settings", appText(Res.string.catalog_camera_open_settings, AppLanguage.English))
        assertEquals("Ouvrir les réglages de l’application", appText(Res.string.catalog_camera_open_settings, AppLanguage.French))
    }

    @Test
    fun galleryActionLabelsDistinguishTheImageInBothLanguages() {
        for (language in AppLanguage.entries) {
            for (resource in listOf(Res.string.catalog_gallery_remove, Res.string.catalog_gallery_set_cover)) {
                val template = appText(resource, language)
                assertTrue(template.contains("{position}"))
                assertNotEquals(template.replace("{position}", "1"), template.replace("{position}", "2"))
            }
        }
    }
}
