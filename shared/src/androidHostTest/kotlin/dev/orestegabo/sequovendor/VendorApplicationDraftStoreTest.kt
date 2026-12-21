package dev.orestegabo.sequovendor

import dev.orestegabo.sequovendor.core.auth.VendorApplicationDraft
import dev.orestegabo.sequovendor.core.auth.VendorApplicationDraftStore
import dev.orestegabo.sequovendor.core.auth.VendorApplicationProgress
import dev.orestegabo.sequovendor.core.auth.VendorApplicationStep
import dev.orestegabo.sequovendor.core.catalog.InMemoryVendorCatalogDraftStore
import dev.orestegabo.sequovendor.core.catalog.VendorCatalogDraftScope
import dev.orestegabo.sequovendor.core.network.defaultNetworkJson
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.coroutines.runBlocking

class VendorApplicationDraftStoreTest {
    @Test
    fun interruptedApplicationResumesItsStepOnlyForItsAccountAndApiEnvironment() = runBlocking {
        val storage = InMemoryVendorCatalogDraftStore()
        val draft = VendorApplicationDraft(
            displayName = "Applicant",
            businessName = "Boutique de test",
            city = "Lomé",
            neighborhood = "Bè",
            landmark = "Près du marché",
            acknowledged = false,
            shopRole = "MANAGER",
            categories = listOf("GROCERY", "HOME"),
            latitude = 6.14,
            longitude = 1.22,
        )
        val progress = VendorApplicationProgress(draft, VendorApplicationStep.PICKUP, paused = true)
        VendorApplicationDraftStore(storage, "account-one", "https://stage.example.test/", "STAGING").save(progress)

        assertEquals(progress, VendorApplicationDraftStore(storage, "account-one", "https://stage.example.test", "STAGING").load())
        assertNull(VendorApplicationDraftStore(storage, "account-two", "https://stage.example.test", "STAGING").load())
        assertNull(VendorApplicationDraftStore(storage, "account-one", "https://other.example.test", "STAGING").load())
        assertNull(VendorApplicationDraftStore(storage, "account-one", "https://stage.example.test", "PRODUCTION").load())
    }

    @Test
    fun legacyAccountDraftOpensAtTheFirstStepAndKeepsItsAnswers() = runBlocking {
        val storage = InMemoryVendorCatalogDraftStore()
        val previousScope = VendorCatalogDraftScope(
            environment = "STAGING@https://stage.example.test",
            accountId = "account-one",
            merchantId = "first-shop",
            purpose = "vendor-application",
        )
        val draft = VendorApplicationDraft("Applicant", "Shop", "Lomé", "Bè", acknowledged = true)
        storage.write(previousScope, defaultNetworkJson.encodeToString(VendorApplicationDraft.serializer(), draft))

        val store = VendorApplicationDraftStore(storage, "account-one", "https://stage.example.test", "STAGING")
        val restored = assertNotNull(store.load())
        assertEquals(VendorApplicationProgress(draft, VendorApplicationStep.ACCOUNT, paused = false), restored)

        val progress = restored.copy(step = VendorApplicationStep.SHOP, paused = true)
        store.save(progress)
        assertEquals(progress, VendorApplicationDraftStore(storage, "account-one", "https://stage.example.test", "STAGING").load())
    }

    @Test
    fun submittedDraftIsRemovedAndALateAutosaveCannotRestoreIt() = runBlocking {
        val storage = InMemoryVendorCatalogDraftStore()
        val store = VendorApplicationDraftStore(storage, "account-one", "https://stage.example.test")
        val other = VendorApplicationDraftStore(storage, "account-two", "https://stage.example.test")
        val draft = VendorApplicationDraft("Applicant", "Shop", "Lomé", "Bè", acknowledged = true)
        val progress = VendorApplicationProgress(draft, VendorApplicationStep.REVIEW)
        store.save(progress)
        other.save(progress)

        store.clearAfterSubmission()
        store.save(progress.copy(draft = draft.copy(businessName = "Late edit")))

        assertNull(store.load())
        assertNull(VendorApplicationDraftStore(storage, "account-one", "https://stage.example.test").load())
        assertEquals(progress, other.load())
    }
}
