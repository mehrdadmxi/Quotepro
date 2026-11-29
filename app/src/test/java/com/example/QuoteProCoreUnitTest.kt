package com.example

import com.example.core.print.AndroidDocumentPdfExporter
import com.example.core.util.PriceCalculator
import com.example.core.util.ShamsiDateUtils
import com.example.data.mock.DocumentTemplatesCatalog
import com.example.data.mock.MockAuthRepository
import com.example.data.mock.MockStoreRepository
import com.example.data.mock.MockSubscriptionRepository
import com.example.data.mock.WorkspaceCoordinator
import com.example.domain.model.Customer
import com.example.domain.model.DocumentLineItem
import com.example.domain.model.DocumentStatus
import com.example.domain.model.DocumentType
import com.example.domain.model.QuoteDocument
import com.example.domain.model.SignaturePoint
import com.example.domain.model.SignatureStroke
import com.example.domain.model.StoreProfile
import com.example.domain.model.SubscriptionPlan
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * آزمون‌های واحد برای تبدیل تاریخ شمسی، محاسبه‌گر پیش‌فاکتور، خروجی PDF، ثبت‌نام/ورود واقعی و سهمیه روزانه اشتراک.
 */
class QuoteProCoreUnitTest {

    @Test
    fun gregorianToShamsi_convertsNowruzAndKnownDatesCorrectly() {
        val nowruz1405 = ShamsiDateUtils.gregorianToShamsi(2026, 3, 21)
        assertEquals(1405, nowruz1405.year)
        assertEquals(1, nowruz1405.month)
        assertEquals(1, nowruz1405.day)

        val azarDate = ShamsiDateUtils.gregorianToShamsi(2026, 11, 26)
        assertEquals(1405, azarDate.year)
        assertEquals(9, azarDate.month)
        assertEquals(5, azarDate.day)
    }

    @Test
    fun priceCalculator_computesDiscountTaxAndExtraFeeAccurately() {
        val items = listOf(
            DocumentLineItem(
                id = "1",
                title = "کالای نمونه",
                quantity = 2.0,
                unitPrice = 1_000_000L,
                lineDiscount = 100_000L
            )
        )
        val totals = PriceCalculator.calculateDocumentTotals(
            items = items,
            invoiceDiscount = 100_000L,
            taxPercent = 9.0,
            extraFee = 50_000L
        )
        assertEquals(1_900_000L, totals.subtotalAfterLineDiscounts)
        assertEquals(162_000L, totals.taxAmount)
        assertEquals(2_012_000L, totals.grandTotal)
    }

    @Test
    fun subscriptionRepository_enforcesOneFreeDocumentPerDay() = runTest {
        val coordinator = WorkspaceCoordinator(storage = null)
        val repo = MockSubscriptionRepository(coordinator)
        assertEquals(1, repo.subscriptionState.value.remainingDailyQuota)
        assertTrue(repo.consumeDailyQuotaIfApplicable().isSuccess)
        assertEquals(0, repo.subscriptionState.value.remainingDailyQuota)
        assertFalse(repo.consumeDailyQuotaIfApplicable().isSuccess)

        repo.switchPlanPreview(SubscriptionPlan.MONTHLY)
        assertTrue(repo.consumeDailyQuotaIfApplicable().isSuccess)
    }

    @Test
    fun authRepository_isolatesRegisteredUserWorkspaceAndGuild() = runTest {
        val coordinator = WorkspaceCoordinator(storage = null)
        val authRepo = MockAuthRepository(coordinator)
        val storeRepo = MockStoreRepository(coordinator)

        val regResult = authRepo.register(
            fullName = "حسین علوی",
            storeName = "تجهیزات برق البرز",
            guildName = "الکتریکی و نورپردازی",
            phoneOrEmail = "09121112233",
            password = "secret123"
        )
        assertTrue(regResult.isSuccess)
        assertEquals("تجهیزات برق البرز", storeRepo.storeProfile.value.storeName)
        assertEquals("الکتریکی و نورپردازی", storeRepo.storeProfile.value.guildName)
        assertEquals("", storeRepo.storeProfile.value.defaultNotes)

        authRepo.signOut()
        val wrongPass = authRepo.signIn("09121112233", "wrongpass")
        assertTrue(wrongPass.isFailure)

        val validLogin = authRepo.signIn("09121112233", "secret123")
        assertTrue(validLogin.isSuccess)
        assertEquals("الکتریکی و نورپردازی", storeRepo.storeProfile.value.guildName)
    }

    @Test
    fun pdfExporter_buildsStyledRtlPrintHtmlWithGuildAndSignatures() {
        val store = StoreProfile(
            storeName = "گروه صنعتی مهرگان",
            guildName = "تجهیزات صنعتی",
            ownerName = "حسین علوی",
            phone = "02144556677",
            useBuiltInStamp = true,
            sellerSignatureStrokes = listOf(
                SignatureStroke(listOf(SignaturePoint(0.1f, 0.2f), SignaturePoint(0.8f, 0.7f)))
            )
        )
        val doc = QuoteDocument(
            id = "doc_test",
            documentNumber = "QP-1405-1001",
            type = DocumentType.PROFORMA,
            status = DocumentStatus.FINALIZED,
            customer = Customer(id = "c1", fullName = "رضا نوری", phone = "09120001122"),
            issueDateShamsi = ShamsiDateUtils.today(),
            validityDays = 7,
            items = listOf(
                DocumentLineItem(id = "li_1", title = "کلید مینیاتوری", unit = "عدد", quantity = 4.0, unitPrice = 250_000L)
            ),
            notes = "",
            templateId = "tpl_formal",
            signatureStrokes = listOf(
                SignatureStroke(listOf(SignaturePoint(0.2f, 0.3f), SignaturePoint(0.6f, 0.6f)))
            ),
            signerName = "رضا نوری"
        )
        val template = DocumentTemplatesCatalog.templates.first()

        val html = AndroidDocumentPdfExporter.buildDocumentHtml(
            document = doc,
            store = store,
            template = template
        )

        assertTrue(html.contains("""dir="rtl""""))
        assertTrue(html.contains("@media print"))
        assertTrue(html.contains("@page"))
        assertTrue(html.contains(doc.documentNumber))
        assertTrue(html.contains(store.storeName))
        assertTrue(html.contains(store.guildName))
        assertTrue(html.contains("مهر و امضای فروشنده"))
        assertTrue(html.contains("<svg"))
    }
}
