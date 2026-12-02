package com.example.core.util

import android.graphics.Bitmap
import android.graphics.Color
import com.example.domain.model.QuoteDocument
import com.example.domain.model.StoreProfile
import java.io.ByteArrayOutputStream
import kotlin.math.abs

/**
 * مولد مستقل و آفلاین ماتریس و تصویر QR Code مطابق استاندارد ISO/IEC 18004 (حالت Byte + سطح تصحیح خطای M).
 */
object QrCodeGenerator {

    data class QrMatrix(
        val size: Int,
        val modules: Array<BooleanArray>
    ) {
        fun get(row: Int, col: Int): Boolean = modules[row][col]
    }

    private data class VersionSpec(
        val version: Int,
        val totalDataCodewords: Int,
        val ecPerBlock: Int,
        val group1Blocks: Int,
        val group1Data: Int,
        val group2Blocks: Int,
        val group2Data: Int
    )

    // مشخصات استاندارد تصحیح خطای M برای نسخه‌های ۱ تا ۱۵
    private val VERSION_SPECS = listOf(
        VersionSpec(1, 16, 10, 1, 16, 0, 0),
        VersionSpec(2, 28, 16, 1, 28, 0, 0),
        VersionSpec(3, 44, 26, 1, 44, 0, 0),
        VersionSpec(4, 64, 18, 2, 32, 0, 0),
        VersionSpec(5, 86, 24, 2, 43, 0, 0),
        VersionSpec(6, 108, 16, 4, 27, 0, 0),
        VersionSpec(7, 124, 18, 4, 31, 0, 0),
        VersionSpec(8, 154, 22, 2, 38, 2, 39),
        VersionSpec(9, 182, 22, 3, 36, 2, 37),
        VersionSpec(10, 216, 26, 4, 43, 1, 44),
        VersionSpec(11, 254, 30, 1, 50, 4, 51),
        VersionSpec(12, 290, 22, 6, 36, 2, 37),
        VersionSpec(13, 334, 22, 8, 37, 1, 38),
        VersionSpec(14, 365, 24, 4, 40, 5, 41),
        VersionSpec(15, 415, 24, 5, 41, 5, 42)
    )

    private val ALIGNMENT_POSITIONS = arrayOf(
        intArrayOf(), // v1
        intArrayOf(6, 18), // v2
        intArrayOf(6, 22), // v3
        intArrayOf(6, 26), // v4
        intArrayOf(6, 30), // v5
        intArrayOf(6, 34), // v6
        intArrayOf(6, 22, 38), // v7
        intArrayOf(6, 24, 42), // v8
        intArrayOf(6, 26, 46), // v9
        intArrayOf(6, 28, 50), // v10
        intArrayOf(6, 30, 54), // v11
        intArrayOf(6, 32, 58), // v12
        intArrayOf(6, 34, 62), // v13
        intArrayOf(6, 26, 46, 66), // v14
        intArrayOf(6, 26, 48, 70) // v15
    )

    private val GF_EXP = IntArray(512)
    private val GF_LOG = IntArray(256)

    init {
        var x = 1
        for (i in 0 until 255) {
            GF_EXP[i] = x
            GF_LOG[x] = i
            x = x shl 1
            if ((x and 0x100) != 0) {
                x = x xor 0x11D
            }
        }
        for (i in 255 until 512) {
            GF_EXP[i] = GF_EXP[i - 255]
        }
    }

    /**
     * ساخت متن خلاصه رسمی و قابل اسکن برای QR Code سند.
     */
    fun buildInvoiceQrPayload(document: QuoteDocument, store: StoreProfile): String {
        val totals = document.totals
        val raw = buildString {
            appendLine("QuotePro | ${document.type.labelFa}")
            appendLine("شماره: ${document.documentNumber}")
            if (store.storeName.isNotBlank()) appendLine("فروشنده: ${store.storeName}")
            if (store.guildName.isNotBlank()) appendLine("صنف: ${store.guildName}")
            appendLine("خریدار: ${document.customer.displayTitle}")
            if (document.customer.phone.isNotBlank()) appendLine("تماس خریدار: ${document.customer.phone}")
            appendLine("تاریخ: ${document.issueDateShamsi.toNumericString()} | اعتبار: ${document.expiryDateShamsi.toNumericString()}")
            appendLine("اقلام: ${ShamsiDateUtils.toPersianDigits(document.items.size.toString())} ردیف")
            appendLine("مبلغ نهایی: ${ShamsiDateUtils.formatToman(totals.grandTotal)}")
            append("وضعیت: ${document.status.labelFa}")
        }.trim()
        return truncateUtf8(raw, 405)
    }

    private fun truncateUtf8(text: String, maxBytes: Int): String {
        val bytes = text.toByteArray(Charsets.UTF_8)
        if (bytes.size <= maxBytes) return text
        val out = ByteArrayOutputStream()
        for (ch in text) {
            val b = ch.toString().toByteArray(Charsets.UTF_8)
            if (out.size() + b.size > maxBytes) break
            out.write(b)
        }
        return out.toString("UTF-8")
    }

    /**
     * تولید ماتریس QR Code از متن دلخواه (با پشتیبانی کامل از UTF-8 فارسی).
     */
    fun generateMatrix(text: String): QrMatrix {
        val dataBytes = truncateUtf8(text, 412).toByteArray(Charsets.UTF_8)
        val spec = VERSION_SPECS.firstOrNull { s ->
            val charCountBytes = if (s.version >= 10) 2 else 1
            val headerBits = 4 + charCountBytes * 8
            val availableDataBytes = s.totalDataCodewords - (headerBits + 7) / 8
            dataBytes.size <= availableDataBytes
        } ?: VERSION_SPECS.last()

        val codewords = buildDataCodewords(dataBytes, spec)
        val interleaved = interleaveBlocksAndEcc(codewords, spec)

        val size = spec.version * 4 + 17
        val modules = Array(size) { BooleanArray(size) }
        val isFunction = Array(size) { BooleanArray(size) }

        drawFunctionPatterns(spec.version, size, modules, isFunction)
        placeDataBits(interleaved, size, modules, isFunction)

        var bestMask = 0
        var bestPenalty = Int.MAX_VALUE
        for (mask in 0..7) {
            applyMask(mask, size, modules, isFunction)
            drawFormatBits(mask, size, modules)
            val penalty = calculatePenalty(size, modules)
            if (penalty < bestPenalty) {
                bestPenalty = penalty
                bestMask = mask
            }
            applyMask(mask, size, modules, isFunction)
        }

        applyMask(bestMask, size, modules, isFunction)
        drawFormatBits(bestMask, size, modules)

        return QrMatrix(size = size, modules = modules)
    }

    /**
     * رندر QR Code به Bitmap شفاف و خوانا با حاشیه سفید استاندارد (Quiet Zone).
     */
    fun generateBitmap(
        text: String,
        targetSizePx: Int = 600,
        quietZoneModules: Int = 3
    ): Bitmap {
        val matrix = generateMatrix(text)
        val totalModules = matrix.size + quietZoneModules * 2
        val scale = (targetSizePx / totalModules).coerceAtLeast(4)
        val bmpSize = totalModules * scale
        val pixels = IntArray(bmpSize * bmpSize) { Color.WHITE }

        for (r in 0 until matrix.size) {
            for (c in 0 until matrix.size) {
                if (matrix.get(r, c)) {
                    val startY = (r + quietZoneModules) * scale
                    val startX = (c + quietZoneModules) * scale
                    for (dy in 0 until scale) {
                        val rowOffset = (startY + dy) * bmpSize + startX
                        for (dx in 0 until scale) {
                            pixels[rowOffset + dx] = Color.BLACK
                        }
                    }
                }
            }
        }

        return Bitmap.createBitmap(pixels, bmpSize, bmpSize, Bitmap.Config.ARGB_8888)
    }

    private fun buildDataCodewords(data: ByteArray, spec: VersionSpec): IntArray {
        val totalBits = spec.totalDataCodewords * 8
        val bits = ArrayList<Int>(totalBits)

        fun appendBits(value: Int, length: Int) {
            for (i in length - 1 downTo 0) {
                bits.add((value ushr i) and 1)
            }
        }

        // Byte mode indicator = 0100
        appendBits(0b0100, 4)
        val countBits = if (spec.version >= 10) 16 else 8
        appendBits(data.size, countBits)
        for (b in data) {
            appendBits(b.toInt() and 0xFF, 8)
        }

        val terminatorLen = minOf(4, totalBits - bits.size)
        repeat(terminatorLen) { bits.add(0) }
        while (bits.size % 8 != 0) {
            bits.add(0)
        }

        val padBytes = intArrayOf(0xEC, 0x11)
        var padIdx = 0
        while (bits.size < totalBits) {
            appendBits(padBytes[padIdx % 2], 8)
            padIdx++
        }

        val result = IntArray(spec.totalDataCodewords)
        for (i in result.indices) {
            var byteVal = 0
            for (b in 0 until 8) {
                byteVal = (byteVal shl 1) or bits[i * 8 + b]
            }
            result[i] = byteVal
        }
        return result
    }

    private fun gfMul(a: Int, b: Int): Int {
        if (a == 0 || b == 0) return 0
        return GF_EXP[GF_LOG[a] + GF_LOG[b]]
    }

    private fun reedSolomonDivisor(degree: Int): IntArray {
        var result = IntArray(degree)
        result[degree - 1] = 1
        var root = 1
        for (i in 0 until degree) {
            for (j in result.indices) {
                result[j] = gfMul(result[j], root)
                if (j + 1 < result.size) {
                    result[j] = result[j] xor result[j + 1]
                }
            }
            root = gfMul(root, 0x02)
        }
        return result
    }

    private fun computeEcc(data: IntArray, eccLen: Int): IntArray {
        val divisor = reedSolomonDivisor(eccLen)
        val result = IntArray(eccLen)
        for (b in data) {
            val factor = b xor result[0]
            System.arraycopy(result, 1, result, 0, eccLen - 1)
            result[eccLen - 1] = 0
            for (i in 0 until eccLen) {
                result[i] = result[i] xor gfMul(divisor[i], factor)
            }
        }
        return result
    }

    private fun interleaveBlocksAndEcc(data: IntArray, spec: VersionSpec): IntArray {
        val blocks = ArrayList<IntArray>()
        val eccBlocks = ArrayList<IntArray>()
        var offset = 0

        repeat(spec.group1Blocks) {
            val block = data.copyOfRange(offset, offset + spec.group1Data)
            offset += spec.group1Data
            blocks.add(block)
            eccBlocks.add(computeEcc(block, spec.ecPerBlock))
        }
        repeat(spec.group2Blocks) {
            val block = data.copyOfRange(offset, offset + spec.group2Data)
            offset += spec.group2Data
            blocks.add(block)
            eccBlocks.add(computeEcc(block, spec.ecPerBlock))
        }

        val totalOut = data.size + (spec.group1Blocks + spec.group2Blocks) * spec.ecPerBlock
        val out = IntArray(totalOut)
        var outIdx = 0

        val maxBlockLen = maxOf(spec.group1Data, spec.group2Data)
        for (i in 0 until maxBlockLen) {
            for (b in blocks) {
                if (i < b.size) out[outIdx++] = b[i]
            }
        }
        for (i in 0 until spec.ecPerBlock) {
            for (e in eccBlocks) {
                out[outIdx++] = e[i]
            }
        }
        return out
    }

    private fun setFunctionModule(
        r: Int,
        c: Int,
        dark: Boolean,
        modules: Array<BooleanArray>,
        isFunction: Array<BooleanArray>
    ) {
        modules[r][c] = dark
        isFunction[r][c] = true
    }

    private fun drawFinderPattern(
        topRow: Int,
        leftCol: Int,
        size: Int,
        modules: Array<BooleanArray>,
        isFunction: Array<BooleanArray>
    ) {
        for (dr in -1..7) {
            for (dc in -1..7) {
                val r = topRow + dr
                val c = leftCol + dc
                if (r in 0 until size && c in 0 until size) {
                    val dist = maxOf(abs(dr - 3), abs(dc - 3))
                    val dark = dist != 2 && dist != 4
                    setFunctionModule(r, c, dark, modules, isFunction)
                }
            }
        }
    }

    private fun drawAlignmentPattern(
        centerRow: Int,
        centerCol: Int,
        modules: Array<BooleanArray>,
        isFunction: Array<BooleanArray>
    ) {
        for (dr in -2..2) {
            for (dc in -2..2) {
                val dark = maxOf(abs(dr), abs(dc)) != 1
                setFunctionModule(centerRow + dr, centerCol + dc, dark, modules, isFunction)
            }
        }
    }

    private fun drawFunctionPatterns(
        version: Int,
        size: Int,
        modules: Array<BooleanArray>,
        isFunction: Array<BooleanArray>
    ) {
        // الگوهای زمان‌بندی
        for (i in 0 until size) {
            setFunctionModule(6, i, i % 2 == 0, modules, isFunction)
            setFunctionModule(i, 6, i % 2 == 0, modules, isFunction)
        }

        // سه مربع موقعیت‌یاب
        drawFinderPattern(0, 0, size, modules, isFunction)
        drawFinderPattern(0, size - 7, size, modules, isFunction)
        drawFinderPattern(size - 7, 0, size, modules, isFunction)

        // الگوهای هم‌ترازی (نسخه ۲ به بالا)
        val alignPos = ALIGNMENT_POSITIONS[version - 1]
        for (r in alignPos) {
            for (c in alignPos) {
                val overlapsFinder =
                    (r == 6 && c == 6) ||
                        (r == 6 && c == alignPos.last()) ||
                        (r == alignPos.last() && c == 6)
                if (!overlapsFinder) {
                    drawAlignmentPattern(r, c, modules, isFunction)
                }
            }
        }

        // رزرو بیت‌های فرمت و پیکسل تیره ثابت
        for (i in 0..8) {
            if (i != 6) {
                setFunctionModule(8, i, false, modules, isFunction)
                setFunctionModule(i, 8, false, modules, isFunction)
            }
        }
        for (i in 0..7) {
            setFunctionModule(8, size - 1 - i, false, modules, isFunction)
            if (i < 7) {
                setFunctionModule(size - 1 - i, 8, false, modules, isFunction)
            }
        }
        setFunctionModule(size - 8, 8, true, modules, isFunction)

        // بیت‌های نسخه برای نسخه ۷ به بالا
        if (version >= 7) {
            var rem = version
            for (i in 0 until 12) {
                rem = (rem shl 1) xor ((rem ushr 11) * 0x1F25)
            }
            val bits = (version shl 12) or rem
            for (i in 0 until 18) {
                val bit = ((bits ushr i) and 1) != 0
                val a = size - 11 + (i % 3)
                val b = i / 3
                setFunctionModule(a, b, bit, modules, isFunction)
                setFunctionModule(b, a, bit, modules, isFunction)
            }
        }
    }

    private fun placeDataBits(
        codewords: IntArray,
        size: Int,
        modules: Array<BooleanArray>,
        isFunction: Array<BooleanArray>
    ) {
        val totalBits = codewords.size * 8
        var bitIndex = 0
        var upward = true
        var right = size - 1

        while (right >= 1) {
            if (right == 6) right--
            for (step in 0 until size) {
                val r = if (upward) size - 1 - step else step
                for (dx in 0..1) {
                    val c = right - dx
                    if (!isFunction[r][c]) {
                        val dark = if (bitIndex < totalBits) {
                            val cw = codewords[bitIndex ushr 3]
                            ((cw ushr (7 - (bitIndex and 7))) and 1) != 0
                        } else {
                            false
                        }
                        modules[r][c] = dark
                        bitIndex++
                    }
                }
            }
            upward = !upward
            right -= 2
        }
    }

    private fun applyMask(
        mask: Int,
        size: Int,
        modules: Array<BooleanArray>,
        isFunction: Array<BooleanArray>
    ) {
        for (r in 0 until size) {
            for (c in 0 until size) {
                if (!isFunction[r][c]) {
                    val invert = when (mask) {
                        0 -> (r + c) % 2 == 0
                        1 -> r % 2 == 0
                        2 -> c % 3 == 0
                        3 -> (r + c) % 3 == 0
                        4 -> (r / 2 + c / 3) % 2 == 0
                        5 -> (r * c) % 2 + (r * c) % 3 == 0
                        6 -> ((r * c) % 2 + (r * c) % 3) % 2 == 0
                        else -> ((r + c) % 2 + (r * c) % 3) % 2 == 0
                    }
                    if (invert) {
                        modules[r][c] = !modules[r][c]
                    }
                }
            }
        }
    }

    private fun drawFormatBits(mask: Int, size: Int, modules: Array<BooleanArray>) {
        // سطح M دارای کد 00 (eccBits = 0)
        val data = mask and 0x7
        var rem = data
        for (i in 0 until 10) {
            rem = (rem shl 1) xor ((rem ushr 9) * 0x537)
        }
        val bits = ((data shl 10) or rem) xor 0x5412

        for (i in 0..5) modules[8][i] = ((bits ushr i) and 1) != 0
        modules[8][7] = ((bits ushr 6) and 1) != 0
        modules[8][8] = ((bits ushr 7) and 1) != 0
        modules[7][8] = ((bits ushr 8) and 1) != 0
        for (i in 9..14) modules[14 - i][8] = ((bits ushr i) and 1) != 0

        for (i in 0..7) modules[size - 1 - i][8] = ((bits ushr i) and 1) != 0
        for (i in 8..14) modules[8][size - 15 + i] = ((bits ushr i) and 1) != 0
        modules[size - 8][8] = true
    }

    private fun calculatePenalty(size: Int, modules: Array<BooleanArray>): Int {
        var penalty = 0
        // قانون ۱: دنباله‌های افقی و عمودی هم‌رنگ
        for (r in 0 until size) {
            var runColor = modules[r][0]
            var runLen = 1
            for (c in 1 until size) {
                if (modules[r][c] == runColor) {
                    runLen++
                } else {
                    if (runLen >= 5) penalty += 3 + (runLen - 5)
                    runColor = modules[r][c]
                    runLen = 1
                }
            }
            if (runLen >= 5) penalty += 3 + (runLen - 5)
        }
        for (c in 0 until size) {
            var runColor = modules[0][c]
            var runLen = 1
            for (r in 1 until size) {
                if (modules[r][c] == runColor) {
                    runLen++
                } else {
                    if (runLen >= 5) penalty += 3 + (runLen - 5)
                    runColor = modules[r][c]
                    runLen = 1
                }
            }
            if (runLen >= 5) penalty += 3 + (runLen - 5)
        }

        // قانون ۲: بلوک‌های ۲×۲ هم‌رنگ
        for (r in 0 until size - 1) {
            for (c in 0 until size - 1) {
                val color = modules[r][c]
                if (modules[r][c + 1] == color && modules[r + 1][c] == color && modules[r + 1][c + 1] == color) {
                    penalty += 3
                }
            }
        }
        return penalty
    }
}
