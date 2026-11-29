package com.example.data.mock

import com.example.domain.model.DocumentTemplate
import com.example.domain.model.TemplateCategory
import com.example.domain.model.TemplateTier

/**
 * کاتالوگ قالب‌های رسمی و تجاری پیش‌فاکتور و فاکتور.
 */
object DocumentTemplatesCatalog {
    val templates: List<DocumentTemplate> = listOf(
        DocumentTemplate(
            id = "tpl_formal",
            nameFa = "رسمی سرمه‌ای کلاسیک",
            descriptionFa = "سربرگ سرمه‌ای سازمانی، مشخصات کامل طرفین و جدول رسمی با ردیف‌بندی",
            category = TemplateCategory.FORMAL,
            tier = TemplateTier.FREE,
            primaryHex = 0xFF0F2744,
            accentHex = 0xFFCBD5E1,
            isDarkHeader = true
        ),
        DocumentTemplate(
            id = "tpl_simple",
            nameFa = "سفید رسمی مینیمال",
            descriptionFa = "طراحی سفید، خوانا و اداری با حاشیه دقیق مناسب چاپ سیاه‌وسفید و رنگی",
            category = TemplateCategory.SIMPLE,
            tier = TemplateTier.FREE,
            primaryHex = 0xFF1E293B,
            accentHex = 0xFFE2E8F0,
            isDarkHeader = false
        ),
        DocumentTemplate(
            id = "tpl_royal_blue",
            nameFa = "سازمانی آبی لاجوردی",
            descriptionFa = "کادربندی شرکتی با سربرگ آبی لاجوردی و تفکیک شفاف اقلام",
            category = TemplateCategory.FORMAL,
            tier = TemplateTier.FREE,
            primaryHex = 0xFF1E3A8A,
            accentHex = 0xFFDBEAFE,
            isDarkHeader = true
        ),
        DocumentTemplate(
            id = "tpl_emerald_trade",
            nameFa = "تجاری سبز زمردی",
            descriptionFa = "قالب رسمی بازرگانی با رنگ سبز زمردی متین و کادر مهر و امضای مشخص",
            category = TemplateCategory.FORMAL,
            tier = TemplateTier.FREE,
            primaryHex = 0xFF065F46,
            accentHex = 0xFFD1FAE5,
            isDarkHeader = true
        ),
        DocumentTemplate(
            id = "tpl_luxury",
            nameFa = "تشریفاتی زغالی و طلایی",
            descriptionFa = "قاب دوخطی طلایی و سربرگ زغالی ویژه قراردادها و برندهای ممتاز",
            category = TemplateCategory.LUXURY,
            tier = TemplateTier.FREE,
            primaryHex = 0xFF111827,
            accentHex = 0xFFD97706,
            isDarkHeader = true
        )
    )
}
