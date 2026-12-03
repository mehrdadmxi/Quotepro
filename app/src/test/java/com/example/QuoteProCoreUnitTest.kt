package com.example

import androidx.compose.ui.text.AnnotatedString
import com.example.core.print.AndroidDocumentPdfExporter
import com.example.core.util.NumericFormatUtils
import com.example.core.util.PasswordStrengthValidator
import com.example.core.util.PriceCalculator
import com.example.core.util.QrCodeGenerator
import com.example.core.util.ShamsiDateUtils
import com.example.core.util.ThousandSeparatorVisualTransformation
import com.example.data.mock.DocumentTemplatesCatalog
import com.example.data.mock.MockAdminRepository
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * آزمون‌های واحد برای تاریخ شمسی، محاسبه‌گر پیش‌فاکتور، فرمت‌دهی سه‌رقمی اعداد،
 * تولید QR Code آفلاین، پنل ادمین، قفل اشتراک پولی و خروجی PDF.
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
    fun thousandSeparator_formatsFromRightAndMapsOffsetsSafely() {
        assertEquals("1000000", NumericFormatUtils.sanitizeDigits("۱,۰۰۰,۰۰۰ تومان"))
        assertEquals("1,000,000", NumericFormatUtils.formatDigitsWithCommas("1000000"))
        assertEquals("12,345", NumericFormatUtils.formatDigitsWithCommas("۱۲۳۴۵"))

        val vt = ThousandSeparatorVisualTransformation()
        val raw = "1000000"
        val transformed = vt.filter(AnnotatedString(raw))
        assertEquals("1,000,000", transformed.text.text)

        for (i in 0..raw.length) {
            val mapped = transformed.offsetMapping.originalToTransformed(i)
            assertTrue("originalToTransformed($i) out of bounds: $mapped", mapped in 0..transformed.text.text.length)
        }
        for (j in 0..transformed.text.text.length) {
            val mapped = transformed.offsetMapping.transformedToOriginal(j)
            assertTrue("transformedToOriginal($j) out of bounds: $mapped", mapped in 0..raw.length)
        }
    }

    @Test
    fun qrCodeGenerator_createsValidMatrixForPersianInvoice() {
        val store = StoreProfile(
            storeName = "فروشگاه تجهیزات رکن",
            guildName = "تأسیسات و برق صنعتی",
            phone = "02144556677"
        )
        val doc = QuoteDocument(
            id = "doc_qr_1",
            documentNumber = "QP-1405-1001",
            type = DocumentType.PROFORMA,
            status = DocumentStatus.FINALIZED,
            customer = Customer(id = "c1", fullName = "مهندس شریفی", phone = "09123456789"),
            issueDateShamsi = ShamsiDateUtils.today(),
            validityDays = 7,
            items = listOf(
                DocumentLineItem(id = "li1", title = "کلید اتوماتیک", unit = "عدد", quantity = 2.0, unitPrice = 2_500_000L)
            )
        )

        val payload = QrCodeGenerator.buildInvoiceQrPayload(doc, store)
        assertTrue(payload.contains("QP-1405-1001"))
        assertTrue(payload.contains("فروشگاه تجهیزات رکن"))

        val matrix = QrCodeGenerator.generateMatrix(payload)
        assertTrue(matrix.size >= 21)
        assertEquals(0, (matrix.size - 17) % 4)
        // بررسی سه مربع موقعیت‌یاب در گوشه‌های بالا-چپ، بالا-راست و پایین-چپ
        assertTrue(matrix.get(0, 0))
        assertFalse(matrix.get(1, 1))
        assertTrue(matrix.get(3, 3))
        assertTrue(matrix.get(0, matrix.size - 1))
        assertTrue(matrix.get(matrix.size - 1, 0))
    }

    @Test
    fun subscriptionRepository_locksPaidPlansAndRespectsAdminActivation() = runTest {
        val coordinator = WorkspaceCoordinator(storage = null)
        val authRepo = MockAuthRepository(coordinator)
        val subRepo = MockSubscriptionRepository(coordinator)
        val adminRepo = MockAdminRepository(coordinator)

        val reg = authRepo.register(
            fullName = "سارا رضایی",
            storeName = "گالری آفتاب",
            guildName = "تجهیزات اداری",
            phoneOrEmail = "09123334455",
            password = "UserPass@1"
        )
        assertTrue(reg.isSuccess)
        val userId = reg.getOrThrow().userId

        assertEquals(1, subRepo.subscriptionState.value.remainingDailyQuota)
        assertTrue(subRepo.consumeDailyQuotaIfApplicable().isSuccess)
        assertEquals(0, subRepo.subscriptionState.value.remainingDailyQuota)
        assertFalse(subRepo.consumeDailyQuotaIfApplicable().isSuccess)

        // کاربر عادی نمی‌تواند بدون پرداخت طرح را ارتقا دهد
        subRepo.switchPlanPreview(SubscriptionPlan.MONTHLY)
        assertEquals(SubscriptionPlan.FREE, subRepo.subscriptionState.value.activePlan)
        assertFalse(subRepo.consumeDailyQuotaIfApplicable().isSuccess)

        // کاربر عادی نباید به پنل ادمین دسترسی داشته باشد
        assertTrue(adminRepo.updateUserSubscription(userId, SubscriptionPlan.MONTHLY).isFailure)

        // ورود با حساب ادمین و فعال‌سازی اشتراک ماهانه برای کاربر
        assertTrue(authRepo.signIn("09145827568", "09367113091mM@").isSuccess)
        assertTrue(adminRepo.updateUserSubscription(userId, SubscriptionPlan.MONTHLY).isSuccess)

        // ورود مجدد به حساب کاربر و بررسی نامحدود شدن اشتراک
        assertTrue(authRepo.signIn("09123334455", "UserPass@1").isSuccess)
        assertEquals(SubscriptionPlan.MONTHLY, subRepo.subscriptionState.value.activePlan)
        assertTrue(subRepo.consumeDailyQuotaIfApplicable().isSuccess)
    }

    @Test
    fun subscriptionAutoExpiry_downgradesPaidPlanAfterDurationWhileProtectingAdmin() = runTest {
        var nowMillis = 1_760_000_000_000L
        val coordinator = WorkspaceCoordinator(storage = null, nowProvider = { nowMillis })
        val authRepo = MockAuthRepository(coordinator)
        val subRepo = MockSubscriptionRepository(coordinator)
        val adminRepo = MockAdminRepository(coordinator)

        val userId = authRepo.register(
            fullName = "کاربر اشتراکی",
            storeName = "فروشگاه مدت‌دار",
            guildName = "الکتریک",
            phoneOrEmail = "09125551234",
            password = "SubUser@2026"
        ).getOrThrow().userId

        authRepo.signOut()
        assertTrue(authRepo.signIn("09145827568", "09367113091mM@").isSuccess)
        assertTrue(adminRepo.updateUserSubscription(userId, SubscriptionPlan.MONTHLY).isSuccess)
        authRepo.signOut()

        assertTrue(authRepo.signIn("09125551234", "SubUser@2026").isSuccess)
        assertEquals(SubscriptionPlan.MONTHLY, subRepo.subscriptionState.value.activePlan)
        assertEquals(nowMillis + WorkspaceCoordinator.PLAN_MONTHLY_MILLIS, subRepo.subscriptionState.value.planExpiresAtMillis)

        // روز ۲۹: اشتراک ماهانه همچنان فعال است
        nowMillis += 29L * 24L * 60L * 60L * 1000L
        assertFalse(coordinator.enforceSubscriptionExpiry(nowMillis))
        assertEquals(SubscriptionPlan.MONTHLY, subRepo.subscriptionState.value.activePlan)

        // پس از پایان ۳۰ روز: طرح به‌صورت خودکار غیرفعال و به رایگان بازمی‌گردد
        nowMillis += 1L * 24L * 60L * 60L * 1000L
        assertTrue(coordinator.enforceSubscriptionExpiry(nowMillis))
        assertEquals(SubscriptionPlan.FREE, subRepo.subscriptionState.value.activePlan)
        assertEquals(SubscriptionPlan.MONTHLY, subRepo.subscriptionState.value.lastExpiredPlan)
        assertNull(subRepo.subscriptionState.value.planExpiresAtMillis)

        // سهمیه رایگان روزانه (۱ سند) بلافاصله پس از انقضا اعمال می‌شود
        assertTrue(subRepo.consumeDailyQuotaIfApplicable().isSuccess)
        assertFalse(subRepo.consumeDailyQuotaIfApplicable().isSuccess)

        // اشتراک سالانه نیز پس از ۳۶۵ روز منقضی می‌شود
        authRepo.signOut()
        assertTrue(authRepo.signIn("09145827568", "09367113091mM@").isSuccess)
        assertTrue(adminRepo.updateUserSubscription(userId, SubscriptionPlan.YEARLY).isSuccess)
        authRepo.signOut()
        assertTrue(authRepo.signIn("09125551234", "SubUser@2026").isSuccess)
        assertEquals(SubscriptionPlan.YEARLY, subRepo.subscriptionState.value.activePlan)
        nowMillis += WorkspaceCoordinator.PLAN_YEARLY_MILLIS
        assertTrue(coordinator.enforceSubscriptionExpiry(nowMillis))
        assertEquals(SubscriptionPlan.FREE, subRepo.subscriptionState.value.activePlan)
        assertEquals(SubscriptionPlan.YEARLY, subRepo.subscriptionState.value.lastExpiredPlan)
    }

    @Test
    fun adminAuthentication_restrictsRegistrationAndValidatesPassword() = runTest {
        val coordinator = WorkspaceCoordinator(storage = null)
        val authRepo = MockAuthRepository(coordinator)

        val registerAdmin = authRepo.register(
            fullName = "متفرقه",
            storeName = "فروشگاه جعلی",
            guildName = "فنی",
            phoneOrEmail = "09145827568",
            password = "Password@123"
        )
        assertTrue(registerAdmin.isFailure)

        assertTrue(authRepo.signIn("09145827568", "WrongPass@1").isFailure)

        val adminLogin = authRepo.signIn("09145827568", "09367113091mM@")
        assertTrue(adminLogin.isSuccess)
        assertTrue(adminLogin.getOrThrow().isAdmin)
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
            password = "Secret@123"
        )
        assertTrue(regResult.isSuccess)
        assertFalse(regResult.getOrThrow().isAdmin)
        assertEquals("تجهیزات برق البرز", storeRepo.storeProfile.value.storeName)
        assertEquals("الکتریکی و نورپردازی", storeRepo.storeProfile.value.guildName)
        assertEquals("", storeRepo.storeProfile.value.defaultNotes)

        authRepo.signOut()
        val wrongPass = authRepo.signIn("09121112233", "WrongPass@1")
        assertTrue(wrongPass.isFailure)

        val validLogin = authRepo.signIn("09121112233", "Secret@123")
        assertTrue(validLogin.isSuccess)
        assertEquals("الکتریکی و نورپردازی", storeRepo.storeProfile.value.guildName)
    }

    @Test
    fun passwordStrengthValidator_rejectsWeakAndAcceptsStrongPasswords() = runTest {
        val weakSamples = listOf("", "1234", "12345678", "abcdefgh", "Abcdefgh", "Abcdefg1", "Strong 1@")
        weakSamples.forEach { weak ->
            assertFalse("Expected weak password to fail: $weak", PasswordStrengthValidator.evaluate(weak).isStrong)
            assertTrue("Expected validate to fail: $weak", PasswordStrengthValidator.validate(weak).isFailure)
        }

        assertTrue(PasswordStrengthValidator.evaluate("Strong@123").isStrong)
        assertTrue(PasswordStrengthValidator.evaluate("09367113091mM@").isStrong)

        val coordinator = WorkspaceCoordinator(storage = null)
        val authRepo = MockAuthRepository(coordinator)
        assertTrue(
            authRepo.register(
                fullName = "کاربر تست",
                storeName = "فروشگاه تست",
                guildName = "تست",
                phoneOrEmail = "09124445566",
                password = "1234"
            ).isFailure
        )
        assertTrue(authRepo.signIn("09124445566", "1234").isFailure)
        assertTrue(authRepo.signIn("09145827568", "1234").isFailure)
    }

    @Test
    fun workspaceCoordinator_deletesInactiveAccountAfter365DaysAndProtectsAdmin() = runTest {
        var nowMillis = 1_700_000_000_000L
        val coordinator = WorkspaceCoordinator(storage = null, nowProvider = { nowMillis })
        val authRepo = MockAuthRepository(coordinator)
        val storeRepo = MockStoreRepository(coordinator)
        val adminRepo = MockAdminRepository(coordinator)

        val reg = authRepo.register(
            fullName = "مریم کریمی",
            storeName = "نگار سیستم",
            guildName = "کامپیوتر",
            phoneOrEmail = "09127778899",
            password = "Strong@123"
        )
        assertTrue(reg.isSuccess)
        storeRepo.updateStoreProfile(storeRepo.storeProfile.value.copy(phone = "02188990011"))

        assertTrue(authRepo.signIn("09145827568", "09367113091mM@").isSuccess)
        authRepo.signOut()

        // ۳۶۴ روز عدم ورود: پروفایل همچنان محفوظ می‌ماند
        nowMillis += 364L * 24 * 60 * 60 * 1000L
        assertEquals(0, coordinator.purgeInactiveAccounts(nowMillis))
        assertTrue(authRepo.signIn("09127778899", "Strong@123").isSuccess)
        assertEquals("02188990011", storeRepo.storeProfile.value.phone)
        authRepo.signOut()

        // پس از گذشت ۳۶۵ روز کامل از آخرین ورود: حساب کاربر حذف می‌شود اما ادمین محفوظ است
        nowMillis += WorkspaceCoordinator.INACTIVITY_EXPIRY_MILLIS
        val expiredSignIn = authRepo.signIn("09127778899", "Strong@123")
        assertTrue(expiredSignIn.isFailure)

        assertTrue(authRepo.signIn("09145827568", "09367113091mM@").isSuccess)
        assertTrue(adminRepo.accounts.value.none { it.phoneOrEmail == "09127778899" })

        // بررسی اطلاع‌رسانی حذف خودکار در صورت منقضی شدن نشست فعال
        assertTrue(
            authRepo.register(
                fullName = "امیر حسینی",
                storeName = "آوا الکتریک",
                guildName = "برق",
                phoneOrEmail = "09126665544",
                password = "Strong@123"
            ).isSuccess
        )
        assertNull(authRepo.expiredAccountNotice.value)
        nowMillis += WorkspaceCoordinator.INACTIVITY_EXPIRY_MILLIS
        val purged = coordinator.purgeInactiveAccounts(nowMillis)
        assertTrue(purged >= 1)
        assertNull(authRepo.session.value)
        assertNotNull(authRepo.expiredAccountNotice.value)
    }

    @Test
    fun pdfExporter_buildsStyledRtlPrintHtmlWithReadableEmeraldBadgeAndSignatures() {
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
            templateId = "tpl_emerald_trade",
            signatureStrokes = listOf(
                SignatureStroke(listOf(SignaturePoint(0.2f, 0.3f), SignaturePoint(0.6f, 0.6f)))
            ),
            signerName = "رضا نوری"
        )
        val template = DocumentTemplatesCatalog.templates.first { it.id == "tpl_emerald_trade" }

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
        // نشان «پیش‌فاکتور» روی زمینه سبز نعنایی روشن باید رنگ تیره خوانا (#065F46) داشته باشد نه سفید
        assertTrue(html.contains("color: #065f46", ignoreCase = true))
    }
}
