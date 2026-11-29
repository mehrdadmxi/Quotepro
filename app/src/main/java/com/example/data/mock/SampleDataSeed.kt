package com.example.data.mock

import com.example.core.util.ShamsiDateUtils
import com.example.domain.model.CatalogItem
import com.example.domain.model.CatalogItemType
import com.example.domain.model.Customer
import com.example.domain.model.DocumentLineItem
import com.example.domain.model.DocumentStatus
import com.example.domain.model.DocumentTemplate
import com.example.domain.model.DocumentType
import com.example.domain.model.QuoteDocument
import com.example.domain.model.SignaturePoint
import com.example.domain.model.SignatureStroke
import com.example.domain.model.StoreProfile
import com.example.domain.model.TemplateCategory
import com.example.domain.model.TemplateTier

/**
 * داده‌های آزمایشی واقع‌گرایانه برای راه‌اندازی اولیه QuotePro در بازار کسب‌وکارهای ایرانی.
 */
object SampleDataSeed {

    val defaultStoreProfile = StoreProfile(
        storeName = "بازرگانی و تجهیزات هوشمند پارس‌تک",
        ownerName = "امیرحسین رضایی",
        phone = "۰۲۱-۸۸۷۷۶۶۵۵",
        mobile = "۰۹۱۲۳۴۵۶۷۸۹",
        economicCode = "۴۱۱۵۶۷۸۹۰۱۲۳",
        nationalId = "۱۰۱۰۲۹۳۸۴۷۵",
        postalCode = "۱۵۸۷۶۴۳۲۱۱",
        address = "تهران، خیابان ولیعصر، بالاتر از میدان ونک، برج نگار، طبقه ۴، واحد ۱۲",
        useSampleLogo = true,
        useBuiltInStamp = true,
        defaultTaxPercent = 9.0,
        defaultValidityDays = 7,
        defaultNotes = "اعتبار این پیش‌فاکتور ۷ روز کاری است. تحویل کالا پس از تأیید نهایی و واریز پیش‌پرداخت انجام می‌شود."
    )

    val sampleCustomers = listOf(
        Customer(
            id = "cust_1",
            fullName = "مهندس محمدجواد کریمی",
            companyName = "شرکت فناوری داده‌پردازی نوین",
            phone = "۰۹۱۲۴۴۵۵۶۶۷",
            nationalOrEconomicCode = "۱۴۰۰۹۸۷۶۵۴۳",
            address = "تهران، بلوار کشاورز، پلاک ۱۲۴، طبقه ۳",
            notes = "مشتری سازمانی - تسویه حساب ۴۸ ساعته",
            createdAtShamsi = ShamsiDateUtils.daysAgo(25)
        ),
        Customer(
            id = "cust_2",
            fullName = "خانم سارا احمدی",
            companyName = "معماری و دکوراسیون افق",
            phone = "۰۹۱۳۲۲۱۱۸۸۹",
            nationalOrEconomicCode = "۰۰۸۴۳۲۱۹۸۷",
            address = "اصفهان، خیابان چهارباغ بالا، مجتمع تجاری کوثر",
            notes = "سفارش پروژه‌ای تجهیزات اداری",
            createdAtShamsi = ShamsiDateUtils.daysAgo(18)
        ),
        Customer(
            id = "cust_3",
            fullName = "آقای رضا محسنی",
            companyName = "فروشگاه زنجیره‌ای سپهر",
            phone = "۰۹۱۵۷۷۶۶۵۵۴",
            nationalOrEconomicCode = "۱۰۳۸۰۴۵۶۱۲۰",
            address = "مشهد، بلوار سجاد، نبش بهارستان ۴",
            notes = "نیاز به فاکتور رسمی با ارزش افزوده",
            createdAtShamsi = ShamsiDateUtils.daysAgo(10)
        ),
        Customer(
            id = "cust_4",
            fullName = "دکتر علی اکبری",
            companyName = "کلینیک تخصصی مهرگان",
            phone = "۰۹۱۷۳۳۲۲۱۱۰",
            nationalOrEconomicCode = "۲۲۹۱۸۴۷۵۶۳",
            address = "شیراز، خیابان زند، ساختمان پزشکان پارسا",
            notes = "نصب و پشتیبانی تجهیزات شبکه",
            createdAtShamsi = ShamsiDateUtils.daysAgo(5)
        ),
        Customer(
            id = "cust_5",
            fullName = "مهندس نیما شریفی",
            companyName = "",
            phone = "۰۹۳۵۹۹۸۸۷۷۶",
            nationalOrEconomicCode = "۰۰۱۷۶۵۴۳۲۱",
            address = "کرج، گوهردشت، خیابان آزادی، پلاک ۴۲",
            notes = "خریدار تجهیزات فروشگاهی",
            createdAtShamsi = ShamsiDateUtils.daysAgo(2)
        )
    )

    val sampleCatalogItems = listOf(
        CatalogItem(
            id = "cat_1",
            title = "لپ‌تاپ مهندسی ProBook G10",
            sku = "LP-405",
            unit = "دستگاه",
            unitPrice = 48_500_000L,
            type = CatalogItemType.PRODUCT,
            description = "پردازنده Core i7، رم ۱۶ گیگابایت، حافظه SSD 1TB"
        ),
        CatalogItem(
            id = "cat_2",
            title = "مانیتور ۲۷ اینچ IPS طراحی",
            sku = "MN-270",
            unit = "دستگاه",
            unitPrice = 16_200_000L,
            type = CatalogItemType.PRODUCT,
            description = "رزولوشن QHD با پوشش رنگ ۹۹٪ sRGB"
        ),
        CatalogItem(
            id = "cat_3",
            title = "نصب و پیکربندی شبکه داخلی و سرور",
            sku = "SRV-101",
            unit = "پروژه",
            unitPrice = 12_000_000L,
            type = CatalogItemType.SERVICE,
            description = "راه‌اندازی کامل رک، سوئیچ و تنظیمات امنیتی"
        ),
        CatalogItem(
            id = "cat_4",
            title = "چاپگر لیزری چندکاره اداری",
            sku = "PR-330",
            unit = "دستگاه",
            unitPrice = 14_800_000L,
            type = CatalogItemType.PRODUCT,
            description = "چاپ دو رو، اسکنر شبکه و اتصال بی‌سیم"
        ),
        CatalogItem(
            id = "cat_5",
            title = "پشتیبانی فنی و نگهداری ماهانه",
            sku = "SUP-012",
            unit = "ماه",
            unitPrice = 6_500_000L,
            type = CatalogItemType.SERVICE,
            description = "پاسخگویی ۲۴ ساعته و بازدید دوره‌ای هفتگی"
        ),
        CatalogItem(
            id = "cat_6",
            title = "کابل شبکه Cat6 تمام مس",
            sku = "CBL-600",
            unit = "متر",
            unitPrice = 45_000L,
            type = CatalogItemType.PRODUCT,
            description = "کیفیت صادراتی مناسب زیرساخت اداری"
        ),
        CatalogItem(
            id = "cat_7",
            title = "طراحی و پیاده‌سازی وب‌سایت شرکتی",
            sku = "WEB-202",
            unit = "پروژه",
            unitPrice = 24_000_000L,
            type = CatalogItemType.SERVICE,
            description = "طراحی واکنش‌گرا، سئو پایه و پنل مدیریت فارسی"
        ),
        CatalogItem(
            id = "cat_8",
            title = "اسکنر بارکد بی‌سیم فروشگاهی",
            sku = "SCN-118",
            unit = "عدد",
            unitPrice = 4_200_000L,
            type = CatalogItemType.PRODUCT,
            description = "پشتیبانی از بارکدهای ۱D و QR با پایه شارژ"
        )
    )

    val sampleTemplates = listOf(
        DocumentTemplate(
            id = "tpl_simple",
            nameFa = "ساده و مینیمال",
            descriptionFa = "طراحی تمیز، سفید و سبک برای صدور سریع روزانه",
            category = TemplateCategory.SIMPLE,
            tier = TemplateTier.FREE,
            primaryHex = 0xFF1D63DC,
            accentHex = 0xFFE8F0FE,
            isDarkHeader = false
        ),
        DocumentTemplate(
            id = "tpl_formal",
            nameFa = "رسمی اداری",
            descriptionFa = "ساختار جدولی استاندارد مناسب شرکت‌ها و ارگان‌ها",
            category = TemplateCategory.FORMAL,
            tier = TemplateTier.FREE,
            primaryHex = 0xFF0F2744,
            accentHex = 0xFFF1F5F9,
            isDarkHeader = true
        ),
        DocumentTemplate(
            id = "tpl_modern_blue",
            nameFa = "مدرن آبی سازمانی",
            descriptionFa = "کارت‌بندی مدرن با هدر سرمه‌ای و خطوط تراز دقیق",
            category = TemplateCategory.FORMAL,
            tier = TemplateTier.PAID,
            primaryHex = 0xFF1E40AF,
            accentHex = 0xFFDBEAFE,
            isDarkHeader = true
        ),
        DocumentTemplate(
            id = "tpl_luxury_gold",
            nameFa = "لوکس سرمه‌ای و طلایی",
            descriptionFa = "سربرگ سرمه‌ای سلطنتی با نشانگرهای طلایی ویژه برندهای خاص",
            category = TemplateCategory.LUXURY,
            tier = TemplateTier.PAID,
            primaryHex = 0xFF0B1F3A,
            accentHex = 0xFFD97706,
            isDarkHeader = true
        ),
        DocumentTemplate(
            id = "tpl_classic_corp",
            nameFa = "کلاسیک تجاری ویژه",
            descriptionFa = "کادربندی دوخطه کلاسیک با تأکید ویژه بر مهر و امضای رسمی",
            category = TemplateCategory.LUXURY,
            tier = TemplateTier.PAID,
            primaryHex = 0xFF16365D,
            accentHex = 0xFF0EA5E9,
            isDarkHeader = false
        )
    )

    private val sampleSignature = listOf(
        SignatureStroke(
            listOf(
                SignaturePoint(0.15f, 0.65f),
                SignaturePoint(0.28f, 0.35f),
                SignaturePoint(0.36f, 0.62f),
                SignaturePoint(0.50f, 0.32f),
                SignaturePoint(0.62f, 0.58f),
                SignaturePoint(0.78f, 0.45f),
                SignaturePoint(0.86f, 0.50f)
            )
        ),
        SignatureStroke(
            listOf(
                SignaturePoint(0.22f, 0.76f),
                SignaturePoint(0.54f, 0.72f),
                SignaturePoint(0.82f, 0.74f)
            )
        )
    )

    fun buildInitialDocuments(): List<QuoteDocument> {
        val today = ShamsiDateUtils.today()
        return listOf(
            QuoteDocument(
                id = "doc_1001",
                documentNumber = "QP-۱۴۰۵-۱۰۰۱",
                type = DocumentType.PROFORMA,
                status = DocumentStatus.APPROVED,
                customer = sampleCustomers[0],
                issueDateShamsi = today,
                validityDays = 7,
                items = listOf(
                    DocumentLineItem("li_1", "cat_1", "لپ‌تاپ مهندسی ProBook G10", "دستگاه", 2.0, 48_500_000L, 1_500_000L),
                    DocumentLineItem("li_2", "cat_3", "نصب و پیکربندی شبکه داخلی و سرور", "پروژه", 1.0, 12_000_000L, 0L)
                ),
                invoiceDiscount = 1_000_000L,
                taxPercent = 9.0,
                extraFee = 850_000L,
                notes = "تحویل تجهیزات در محل شرکت با گارانتی ۲۴ ماهه.",
                templateId = "tpl_formal",
                includeLogo = true,
                includeStamp = true,
                signatureStrokes = sampleSignature,
                signerName = "محمدجواد کریمی",
                signedAtShamsi = today.toNumericString(),
                createdAtMillis = System.currentTimeMillis() - 3_600_000L
            ),
            QuoteDocument(
                id = "doc_1002",
                documentNumber = "QP-۱۴۰۵-۱۰۰۲",
                type = DocumentType.PROFORMA,
                status = DocumentStatus.SENT,
                customer = sampleCustomers[1],
                issueDateShamsi = today,
                validityDays = 10,
                items = listOf(
                    DocumentLineItem("li_3", "cat_2", "مانیتور ۲۷ اینچ IPS طراحی", "دستگاه", 3.0, 16_200_000L, 0L),
                    DocumentLineItem("li_4", "cat_4", "چاپگر لیزری چندکاره اداری", "دستگاه", 1.0, 14_800_000L, 500_000L)
                ),
                invoiceDiscount = 0L,
                taxPercent = 9.0,
                extraFee = 450_000L,
                notes = "ارسال به اصفهان از طریق باربری بیمه شده.",
                templateId = "tpl_simple",
                includeLogo = true,
                includeStamp = true,
                createdAtMillis = System.currentTimeMillis() - 7_200_000L
            ),
            QuoteDocument(
                id = "doc_1003",
                documentNumber = "INV-۱۴۰۵-۱۰۰۳",
                type = DocumentType.INVOICE,
                status = DocumentStatus.APPROVED,
                customer = sampleCustomers[2],
                issueDateShamsi = ShamsiDateUtils.daysAgo(2),
                validityDays = 15,
                items = listOf(
                    DocumentLineItem("li_5", "cat_8", "اسکنر بارکد بی‌سیم فروشگاهی", "عدد", 5.0, 4_200_000L, 0L),
                    DocumentLineItem("li_6", "cat_6", "کابل شبکه Cat6 تمام مس", "متر", 150.0, 45_000L, 0L)
                ),
                invoiceDiscount = 750_000L,
                taxPercent = 9.0,
                extraFee = 300_000L,
                notes = "فاکتور فروش قطعی با تسویه نقدی.",
                templateId = "tpl_luxury_gold",
                includeLogo = true,
                includeStamp = true,
                signatureStrokes = sampleSignature,
                signerName = "رضا محسنی",
                signedAtShamsi = ShamsiDateUtils.daysAgo(2).toNumericString(),
                createdAtMillis = System.currentTimeMillis() - 172_800_000L
            ),
            QuoteDocument(
                id = "doc_1004",
                documentNumber = "QP-۱۴۰۵-۱۰۰۴",
                type = DocumentType.PROFORMA,
                status = DocumentStatus.DRAFT,
                customer = sampleCustomers[3],
                issueDateShamsi = ShamsiDateUtils.daysAgo(4),
                validityDays = 7,
                items = listOf(
                    DocumentLineItem("li_7", "cat_7", "طراحی و پیاده‌سازی وب‌سایت شرکتی", "پروژه", 1.0, 24_000_000L, 0L),
                    DocumentLineItem("li_8", "cat_5", "پشتیبانی فنی و نگهداری ماهانه", "ماه", 3.0, 6_500_000L, 1_500_000L)
                ),
                invoiceDiscount = 0L,
                taxPercent = 0.0,
                extraFee = 0L,
                notes = "پیش‌نویس جهت بررسی مدیریت کلینیک.",
                templateId = "tpl_simple",
                includeLogo = true,
                includeStamp = false,
                createdAtMillis = System.currentTimeMillis() - 345_600_000L
            )
        )
    }
}
