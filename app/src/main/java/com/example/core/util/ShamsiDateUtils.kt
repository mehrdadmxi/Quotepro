package com.example.core.util

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Calendar
import java.util.Locale

/**
 * ابزارهای تبدیل و قالب‌بندی تاریخ شمسی (جلالی)، ارقام فارسی و مبالغ ریالی/تومانی.
 * این کلاس بدون وابستگی به کتابخانه‌های خارجی طراحی شده است تا در تمام بخش‌های برنامه قابل استفاده باشد.
 */
object ShamsiDateUtils {

    private val persianDigits = charArrayOf('۰', '۱', '۲', '۳', '۴', '۵', '۶', '۷', '۸', '۹')

    private val persianMonths = listOf(
        "فروردین", "اردیبهشت", "خرداد", "تیر", "مرداد", "شهریور",
        "مهر", "آبان", "آذر", "دی", "بهمن", "اسفند"
    )

    private val numberFormatter = DecimalFormat("#,###", DecimalFormatSymbols(Locale.US))

    /**
     * ساختار تاریخ شمسی شامل سال، ماه و روز.
     */
    data class ShamsiDate(
        val year: Int,
        val month: Int,
        val day: Int
    ) {
        /** نمایش استاندارد عددی به صورت ۱۴۰۵/۰۹/۰۵ */
        fun toNumericString(): String {
            val y = year.toString().padStart(4, '0')
            val m = month.toString().padStart(2, '0')
            val d = day.toString().padStart(2, '0')
            return toPersianDigits("$y/$m/$d")
        }

        /** نمایش متنی خوانا به صورت ۵ آذر ۱۴۰۵ */
        fun toReadableString(): String {
            val monthName = persianMonths.getOrElse(month - 1) { "" }
            return toPersianDigits("$day $monthName $year")
        }
    }

    /**
     * تبدیل ارقام انگلیسی در یک رشته به ارقام فارسی.
     */
    fun toPersianDigits(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            if (ch in '0'..'9') {
                sb.append(persianDigits[ch - '0'])
            } else {
                sb.append(ch)
            }
        }
        return sb.toString()
    }

    /**
     * تبدیل ارقام فارسی یا عربی به انگلیسی برای پردازش‌های عددی.
     */
    fun toEnglishDigits(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            when (ch) {
                in '۰'..'۹' -> sb.append(('0'.code + (ch.code - '۰'.code)).toChar())
                in '٠'..'٩' -> sb.append(('0'.code + (ch.code - '٠'.code)).toChar())
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    /**
     * قالب‌بندی مبلغ عددی به تومان با جداکننده هزارگان و ارقام فارسی.
     */
    fun formatToman(amount: Long, includeUnit: Boolean = true): String {
        val formatted = toPersianDigits(numberFormatter.format(amount))
        return if (includeUnit) "$formatted تومان" else formatted
    }

    /**
     * دریافت تاریخ شمسی امروز بر اساس تقویم سیستم.
     */
    fun today(): ShamsiDate {
        val cal = Calendar.getInstance()
        return gregorianToShamsi(
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    /**
     * محاسبه تاریخ شمسی پس از افزودن تعداد روز مشخص (برای محاسبه تاریخ اعتبار پیش‌فاکتور).
     */
    fun addDaysFromToday(daysToAdd: Int): ShamsiDate {
        val cal = Calendar.getInstance()
        cal.add(Calendar.DAY_OF_YEAR, daysToAdd)
        return gregorianToShamsi(
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    /**
     * محاسبه تاریخ شمسی با اختلاف روز نسبت به امروز (برای داده‌های آزمایشی واقعی).
     */
    fun daysAgo(days: Int): ShamsiDate = addDaysFromToday(-days)

    /**
     * تبدیل تاریخ میلادی به هجری شمسی با الگوریتم استاندارد و دقیق.
     */
    fun gregorianToShamsi(gYear: Int, gMonth: Int, gDay: Int): ShamsiDate {
        val gDaysInMonth = intArrayOf(0, 31, 59, 90, 120, 151, 181, 212, 243, 273, 304, 334)
        var gy = gYear - 1600
        var gm = gMonth - 1
        var gd = gDay - 1

        var gDayNo = 365 * gy + (gy + 3) / 4 - (gy + 99) / 100 + (gy + 399) / 400
        gDayNo += gDaysInMonth[gm] + gd
        if (gm > 1 && ((gYear % 4 == 0 && gYear % 100 != 0) || (gYear % 400 == 0))) {
            gDayNo++
        }

        var jDayNo = gDayNo - 79
        val jNp = jDayNo / 12053
        jDayNo %= 12053

        var jy = 979 + 33 * jNp + 4 * (jDayNo / 1461)
        jDayNo %= 1461

        if (jDayNo >= 366) {
            jy += (jDayNo - 1) / 365
            jDayNo = (jDayNo - 1) % 365
        }

        val jMonthDays = intArrayOf(31, 31, 31, 31, 31, 31, 30, 30, 30, 30, 30, 29)
        var jm = 0
        while (jm < 11 && jDayNo >= jMonthDays[jm]) {
            jDayNo -= jMonthDays[jm]
            jm++
        }
        val jd = jDayNo + 1

        return ShamsiDate(year = jy, month = jm + 1, day = jd)
    }

    /**
     * افزودن روز به یک تاریخ شمسی داده‌شده.
     */
    fun addDays(date: ShamsiDate, days: Int): ShamsiDate {
        var year = date.year
        var month = date.month
        var day = date.day + days

        fun daysInMonth(y: Int, m: Int): Int = when {
            m <= 6 -> 31
            m <= 11 -> 30
            isLeapShamsiYear(y) -> 30
            else -> 29
        }

        while (day > daysInMonth(year, month)) {
            day -= daysInMonth(year, month)
            month++
            if (month > 12) {
                month = 1
                year++
            }
        }
        while (day < 1) {
            month--
            if (month < 1) {
                month = 12
                year--
            }
            day += daysInMonth(year, month)
        }
        return ShamsiDate(year, month, day)
    }

    fun isLeapShamsiYear(year: Int): Boolean {
        val remainders = intArrayOf(1, 5, 9, 13, 17, 22, 26, 30)
        return (year % 33) in remainders
    }
}
