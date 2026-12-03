package com.example.domain.model

import com.example.core.util.PriceCalculator
import com.example.core.util.ShamsiDateUtils

/**
 * اطلاعات نشست کاربر احراز هویت‌شده.
 * در نسخه‌های آتی به Firebase Auth متصل خواهد شد.
 */
data class UserSession(
    val userId: String,
    val fullName: String,
    val phoneOrEmail: String,
    val isLoggedIn: Boolean,
    val isAdmin: Boolean = false,
    val createdAtShamsi: String = "",
    val lastLoginAtShamsi: String = "",
    val lastLoginAtMillis: Long = 0L
)

/**
 * اطلاعات کامل فروشگاه یا کسب‌وکار صادرکننده سند.
 */
data class StoreProfile(
    val storeName: String = "",
    val guildName: String = "",
    val ownerName: String = "",
    val phone: String = "",
    val mobile: String = "",
    val economicCode: String = "",
    val nationalId: String = "",
    val postalCode: String = "",
    val address: String = "",
    val logoUri: String? = null,
    val stampUri: String? = null,
    val useBuiltInStamp: Boolean = false,
    val sellerSignatureUri: String? = null,
    val sellerSignatureStrokes: List<SignatureStroke> = emptyList(),
    val defaultTaxPercent: Double = 9.0,
    val defaultValidityDays: Int = 7,
    val defaultNotes: String = ""
) {
    val hasSellerSignature: Boolean
        get() = !sellerSignatureUri.isNullOrBlank() || sellerSignatureStrokes.isNotEmpty()
}

/**
 * اطلاعات مشتری یا شرکت خریدار.
 */
data class Customer(
    val id: String,
    val fullName: String,
    val companyName: String = "",
    val phone: String,
    val nationalOrEconomicCode: String = "",
    val address: String = "",
    val notes: String = "",
    val createdAtShamsi: ShamsiDateUtils.ShamsiDate = ShamsiDateUtils.today()
) {
    val displayTitle: String
        get() = if (companyName.isNotBlank()) "$companyName ($fullName)" else fullName
}

/**
 * نوع آیتم قابل فروش: کالا یا خدمت.
 */
enum class CatalogItemType(val labelFa: String) {
    PRODUCT("کالا"),
    SERVICE("خدمت")
}

/**
 * مدل کالا یا خدمت ثبت‌شده در فهرست فروشگاه.
 */
data class CatalogItem(
    val id: String,
    val title: String,
    val sku: String = "",
    val unit: String = "عدد",
    val unitPrice: Long,
    val type: CatalogItemType = CatalogItemType.PRODUCT,
    val description: String = ""
)

/**
 * نوع سند مالی: پیش‌فاکتور یا فاکتور نهایی.
 */
enum class DocumentType(val labelFa: String) {
    PROFORMA("پیش‌فاکتور"),
    INVOICE("فاکتور فروش")
}

/**
 * وضعیت سند در چرخه فروش.
 */
enum class DocumentStatus(val labelFa: String) {
    DRAFT("پیش‌نویس"),
    FINALIZED("نهایی‌شده"),
    SENT("ارسال‌شده"),
    APPROVED("تأییدشده"),
    CONVERTED("تبدیل به فاکتور")
}

/**
 * یک ردیف کالا یا خدمت درون پیش‌فاکتور یا فاکتور.
 */
data class DocumentLineItem(
    val id: String,
    val catalogItemId: String? = null,
    val title: String,
    val unit: String = "عدد",
    val quantity: Double = 1.0,
    val unitPrice: Long = 0L,
    val lineDiscount: Long = 0L
) {
    val lineTotal: Long
        get() = PriceCalculator.calculateLineTotal(this)
}

/**
 * مختصات یک خط از امضای دستی مشتری روی صفحه لمسی (نرمال‌شده در بازه ۰ تا ۱).
 */
data class SignaturePoint(val x: Float, val y: Float)

data class SignatureStroke(val points: List<SignaturePoint>)

/**
 * سبک بصری و سطح دسترسی قالب سند.
 */
enum class TemplateTier(val labelFa: String) {
    FREE("رایگان"),
    PAID("حرفه‌ای")
}

enum class TemplateCategory(val labelFa: String) {
    SIMPLE("ساده"),
    FORMAL("رسمی"),
    LUXURY("لوکس")
}

/**
 * قالب طراحی پیش‌فاکتور و فاکتور.
 */
data class DocumentTemplate(
    val id: String,
    val nameFa: String,
    val descriptionFa: String,
    val category: TemplateCategory,
    val tier: TemplateTier,
    val primaryHex: Long,
    val accentHex: Long,
    val isDarkHeader: Boolean
)

/**
 * مدل جامع پیش‌فاکتور یا فاکتور فروش.
 */
data class QuoteDocument(
    val id: String,
    val documentNumber: String,
    val type: DocumentType,
    val status: DocumentStatus,
    val customer: Customer,
    val issueDateShamsi: ShamsiDateUtils.ShamsiDate,
    val validityDays: Int,
    val items: List<DocumentLineItem>,
    val invoiceDiscount: Long = 0L,
    val taxPercent: Double = 9.0,
    val extraFee: Long = 0L,
    val notes: String = "",
    val templateId: String = "tpl_simple",
    val includeLogo: Boolean = true,
    val includeStamp: Boolean = true,
    val signatureStrokes: List<SignatureStroke> = emptyList(),
    val signerName: String = "",
    val signedAtShamsi: String = "",
    val createdAtMillis: Long = System.currentTimeMillis()
) {
    val expiryDateShamsi: ShamsiDateUtils.ShamsiDate
        get() = ShamsiDateUtils.addDays(issueDateShamsi, validityDays)

    val totals
        get() = PriceCalculator.calculateDocumentTotals(
            items = items,
            invoiceDiscount = invoiceDiscount,
            taxPercent = taxPercent,
            extraFee = extraFee
        )

    val hasSignature: Boolean
        get() = signatureStrokes.isNotEmpty()
}

/**
 * پلن‌های اشتراک QuotePro.
 */
enum class SubscriptionPlan(
    val titleFa: String,
    val priceFa: String,
    val periodFa: String,
    val dailyLimit: Int?,
    val descriptionFa: String
) {
    FREE(
        titleFa = "پلن رایگان",
        priceFa = "۰ تومان",
        periodFa = "همیشگی",
        dailyLimit = 1,
        descriptionFa = "امکان نهایی‌سازی روزانه ۱ سند با قالب‌های رایگان"
    ),
    MONTHLY(
        titleFa = "اشتراک ماهانه",
        priceFa = "۰.۶۷ دلار",
        periodFa = "ماهانه (0.67 USD)",
        dailyLimit = null,
        descriptionFa = "نهایی‌سازی نامحدود اسناد و دسترسی کامل به همه قالب‌های رسمی و لوکس"
    ),
    YEARLY(
        titleFa = "اشتراک سالانه",
        priceFa = "۵ دلار",
        periodFa = "سالانه (5.00 USD)",
        dailyLimit = null,
        descriptionFa = "نهایی‌سازی نامحدود اسناد، تمام قالب‌های لوکس و اولویت در امکانات ابری آتی"
    )
}

/**
 * وضعیت اشتراک و سهمیه روزانه کاربر.
 */
data class SubscriptionState(
    val activePlan: SubscriptionPlan = SubscriptionPlan.FREE,
    val dailyFreeLimit: Int = 1,
    val finalizedTodayCount: Int = 0,
    val planExpiryShamsi: String = "نامحدود (رایگان)",
    val planStartedAtMillis: Long? = null,
    val planExpiresAtMillis: Long? = null,
    val lastExpiredPlan: SubscriptionPlan? = null
) {
    val remainingDailyQuota: Int
        get() = if (activePlan == SubscriptionPlan.FREE) {
            (dailyFreeLimit - finalizedTodayCount).coerceAtLeast(0)
        } else {
            Int.MAX_VALUE
        }

    val canFinalizeToday: Boolean
        get() = activePlan != SubscriptionPlan.FREE || finalizedTodayCount < dailyFreeLimit
}
