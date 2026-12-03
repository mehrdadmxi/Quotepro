package com.example.data.mock

import com.example.domain.model.DocumentTemplate
import com.example.domain.model.TemplateCategory
import com.example.domain.model.TemplateLayoutStyle
import com.example.domain.model.TemplateTier

/**
 * کاتالوگ ۸ قالب رسمی، شرکتی و تشریفاتی پیش‌فاکتور و فاکتور با تفکیک سطح اشتراک.
 */
object DocumentTemplatesCatalog {
    val templates: List<DocumentTemplate> = listOf(
        // ۱ و ۲: قالب‌های رایگان (پایه)
        DocumentTemplate(
            id = "tpl_simple",
            nameFa = "سفید اداری مینیمال",
            descriptionFa = "طراحی سفید، خوانا و استاندارد با حاشیه ظریف؛ مناسب چاپ سریع و روزانه",
            category = TemplateCategory.SIMPLE,
            tier = TemplateTier.FREE,
            primaryHex = 0xFF1E293B,
            accentHex = 0xFFE2E8F0,
            isDarkHeader = false,
            layoutStyle = TemplateLayoutStyle.CLEAN_MINIMAL,
            badgeTagFa = "پایه • استاندارد"
        ),
        DocumentTemplate(
            id = "tpl_formal",
            nameFa = "رسمی سرمه‌ای کلاسیک",
            descriptionFa = "سربرگ سرمه‌ای سازمانی با باکس تجمیعی فروشنده/خریدار و جدول رسمی ردیف‌دار",
            category = TemplateCategory.FORMAL,
            tier = TemplateTier.FREE,
            primaryHex = 0xFF0F2744,
            accentHex = 0xFFCBD5E1,
            isDarkHeader = true,
            layoutStyle = TemplateLayoutStyle.CLASSIC_NAVY,
            badgeTagFa = "کلاسیک سازمانی"
        ),

        // ۳، ۴ و ۵: فعال در اشتراک ماهانه و سالانه
        DocumentTemplate(
            id = "tpl_royal_blue",
            nameFa = "شرکتی دو‌ستونه آبی لاجوردی",
            descriptionFa = "کارت‌های مجزای فروشنده و خریدار در کنار هم، نوار تاکیدی کناری و خلاصه مالی برجسته",
            category = TemplateCategory.FORMAL,
            tier = TemplateTier.MONTHLY,
            primaryHex = 0xFF1E3A8A,
            accentHex = 0xFF93C5FD,
            isDarkHeader = true,
            layoutStyle = TemplateLayoutStyle.EXECUTIVE_SPLIT,
            badgeTagFa = "ستونی مدرن"
        ),
        DocumentTemplate(
            id = "tpl_emerald_trade",
            nameFa = "بازرگانی سبز زمردی (کددار)",
            descriptionFa = "دفتر بازرگانی رسمی با ستون‌بندی عمودی کامل، تفکیک کد اقتصادی و مهر فروشگاهی",
            category = TemplateCategory.FORMAL,
            tier = TemplateTier.MONTHLY,
            primaryHex = 0xFF065F46,
            accentHex = 0xFFD1FAE5,
            isDarkHeader = true,
            layoutStyle = TemplateLayoutStyle.COMMERCE_LEDGER,
            badgeTagFa = "بازرگانی رسمی"
        ),
        DocumentTemplate(
            id = "tpl_burgundy_legal",
            nameFa = "حقوقی و قراردادی عنابی کلاسیک",
            descriptionFa = "قاب دوخطی عنابی و کاغذ کرم تشریفاتی با سربرگ اسنادی ویژه قراردادها و مناقصات",
            category = TemplateCategory.FORMAL,
            tier = TemplateTier.MONTHLY,
            primaryHex = 0xFF6B1D2F,
            accentHex = 0xFFF3D5B5,
            isDarkHeader = true,
            layoutStyle = TemplateLayoutStyle.OFFICIAL_LEDGER,
            badgeTagFa = "قراردادی ویژه"
        ),

        // ۶، ۷ و ۸: انحصاری اشتراک سالانه (تمام قالب‌ها فعال)
        DocumentTemplate(
            id = "tpl_luxury",
            nameFa = "تشریفاتی VIP زغالی و طلایی",
            descriptionFa = "قاب طلایی دوخطی، سربرگ مشکی زغالی با پلاک مبلغ طلایی؛ ویژه برندهای ممتاز",
            category = TemplateCategory.LUXURY,
            tier = TemplateTier.YEARLY,
            primaryHex = 0xFF111827,
            accentHex = 0xFFC99A2E,
            isDarkHeader = true,
            layoutStyle = TemplateLayoutStyle.ROYAL_GOLD_FRAME,
            badgeTagFa = "VIP طلایی"
        ),
        DocumentTemplate(
            id = "tpl_diplomatic_teal",
            nameFa = "دیپلماتیک فیروزه‌ای و پلاتینیوم",
            descriptionFa = "طراحی مدرن با سربرگ فیروزه‌ای عمیق، نوار پلاتینیوم و کارت دو‌ستونه اجرایی",
            category = TemplateCategory.LUXURY,
            tier = TemplateTier.YEARLY,
            primaryHex = 0xFF0E4D5C,
            accentHex = 0xFF38BDF8,
            isDarkHeader = true,
            layoutStyle = TemplateLayoutStyle.DIPLOMATIC_BORDER,
            badgeTagFa = "دیپلماتیک مدرن"
        ),
        DocumentTemplate(
            id = "tpl_imperial_crimson",
            nameFa = "سلطنتی لاجورد و رزگلد (سند ممتاز)",
            descriptionFa = "گواهی‌نامه مالی دوخطی لاجوردی با حاشیه رزگلد، سربرگ مدالی و پلاک مهر تشریفاتی",
            category = TemplateCategory.LUXURY,
            tier = TemplateTier.YEARLY,
            primaryHex = 0xFF1A1B41,
            accentHex = 0xFFD49B7E,
            isDarkHeader = true,
            layoutStyle = TemplateLayoutStyle.IMPERIAL_CERTIFICATE,
            badgeTagFa = "ممتاز سالانه"
        )
    )
}
