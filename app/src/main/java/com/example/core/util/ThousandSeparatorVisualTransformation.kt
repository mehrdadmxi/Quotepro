package com.example.core.util

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation

/**
 * ابزارهای پاک‌سازی و قالب‌بندی سه‌رقمی اعداد از سمت راست (مانند 1,000,000) حین تایپ کاربر.
 */
object NumericFormatUtils {

    /**
     * حذف تمام کاراکترهای غیرعددی و تبدیل ارقام فارسی/عربی به انگلیسی برای ذخیره در وضعیت.
     */
    fun sanitizeDigits(raw: String, maxDigits: Int = 15): String {
        val english = ShamsiDateUtils.toEnglishDigits(raw)
        val digitsOnly = buildString(english.length) {
            for (ch in english) {
                if (ch in '0'..'9') append(ch)
            }
        }
        return if (digitsOnly.length > maxDigits) digitsOnly.take(maxDigits) else digitsOnly
    }

    /**
     * درج جداکننده هزارگان از سمت راست در هر ۳ رقم (مثلاً 1000000 -> 1,000,000).
     */
    fun formatDigitsWithCommas(rawDigits: String): String {
        val clean = sanitizeDigits(rawDigits)
        if (clean.isEmpty()) return ""
        val sb = StringBuilder(clean.length + clean.length / 3)
        var count = 0
        for (i in clean.length - 1 downTo 0) {
            if (count > 0 && count % 3 == 0) {
                sb.append(',')
            }
            sb.append(clean[i])
            count++
        }
        return sb.reverse().toString()
    }

    fun parseLong(raw: String, default: Long = 0L): Long {
        val clean = sanitizeDigits(raw)
        return clean.toLongOrNull() ?: default
    }
}

/**
 * تبدیل بصری متن عددی برای نمایش خودکار کاما در هر ۳ رقم از سمت راست بدون تغییر مقدار خام.
 */
class ThousandSeparatorVisualTransformation : VisualTransformation {

    override fun filter(text: AnnotatedString): TransformedText {
        val original = text.text
        if (original.isEmpty()) {
            return TransformedText(text, OffsetMapping.Identity)
        }

        val clean = NumericFormatUtils.sanitizeDigits(original)
        if (clean.isEmpty()) {
            return TransformedText(AnnotatedString(""), object : OffsetMapping {
                override fun originalToTransformed(offset: Int): Int = 0
                override fun transformedToOriginal(offset: Int): Int = 0
            })
        }

        val formatted = NumericFormatUtils.formatDigitsWithCommas(clean)
        val originalLength = original.length

        // نگاشت اندیس هر رقم اصلی به اندیس متناظر در رشته کامادار و بالعکس
        val origToTrans = IntArray(originalLength + 1)
        val transToOrig = IntArray(formatted.length + 1)

        var digitSeen = 0
        val totalDigits = clean.length
        for (i in 0 until originalLength) {
            val transPos = formattedIndexForDigitCount(digitSeen, totalDigits)
            origToTrans[i] = transPos
            val ch = ShamsiDateUtils.toEnglishDigits(original[i].toString()).firstOrNull()
            if (ch != null && ch in '0'..'9') {
                digitSeen++
            }
        }
        origToTrans[originalLength] = formatted.length

        var origDigitIdx = 0
        val origDigitPositions = ArrayList<Int>(totalDigits)
        for (i in 0 until originalLength) {
            val ch = ShamsiDateUtils.toEnglishDigits(original[i].toString()).firstOrNull()
            if (ch != null && ch in '0'..'9') {
                origDigitPositions.add(i)
            }
        }

        for (j in 0 until formatted.length) {
            transToOrig[j] = if (origDigitIdx < origDigitPositions.size) {
                origDigitPositions[origDigitIdx]
            } else {
                originalLength
            }
            if (formatted[j] != ',') {
                origDigitIdx++
            }
        }
        transToOrig[formatted.length] = originalLength

        val mapping = object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int {
                return origToTrans[offset.coerceIn(0, originalLength)]
            }

            override fun transformedToOriginal(offset: Int): Int {
                return transToOrig[offset.coerceIn(0, formatted.length)]
            }
        }

        return TransformedText(AnnotatedString(formatted), mapping)
    }

    private fun formattedIndexForDigitCount(digitsBefore: Int, totalDigits: Int): Int {
        if (digitsBefore <= 0) return 0
        if (digitsBefore >= totalDigits) return totalDigits + (totalDigits - 1) / 3
        val totalCommas = (totalDigits - 1) / 3
        val remainingDigits = totalDigits - digitsBefore
        val commasAfter = (remainingDigits - 1) / 3
        val commasBefore = (totalCommas - commasAfter).coerceAtLeast(0)
        return digitsBefore + commasBefore
    }
}
