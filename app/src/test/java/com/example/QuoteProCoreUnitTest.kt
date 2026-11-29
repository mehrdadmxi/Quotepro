package com.example

import com.example.core.util.PriceCalculator
import com.example.core.util.ShamsiDateUtils
import com.example.data.mock.MockSubscriptionRepository
import com.example.domain.model.DocumentLineItem
import com.example.domain.model.SubscriptionPlan
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * آزمون‌های واحد برای تبدیل تاریخ شمسی، محاسبه‌گر پیش‌فاکتور و سهمیه روزانه اشتراک.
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
        // جمع خالص ردیف = 1,900,000 -> تخفیف کل 100,000 -> مشمول مالیات 1,800,000 -> مالیات 9% = 162,000 -> هزینه جانبی 50,000 -> کل = 2,012,000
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
        val repo = MockSubscriptionRepository()
        assertEquals(1, repo.subscriptionState.value.remainingDailyQuota)
        assertTrue(repo.consumeDailyQuotaIfApplicable().isSuccess)
        assertEquals(0, repo.subscriptionState.value.remainingDailyQuota)
        assertFalse(repo.consumeDailyQuotaIfApplicable().isSuccess)

        repo.switchPlanPreview(SubscriptionPlan.MONTHLY)
        assertTrue(repo.consumeDailyQuotaIfApplicable().isSuccess)
    }
}
