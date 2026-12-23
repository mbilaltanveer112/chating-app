package com.example.ui.components

import java.nio.charset.StandardCharsets

/**
 * Lightweight pure-Kotlin ISO/IEC 18004 QR Code encoder (Byte mode, ECC Level L, Versions 1..4)
 * supporting UTF-8 payloads up to 78 bytes with zero external dependencies.
 */
object QrMatrixEncoder {

    private data class VersionSpec(
        val version: Int,
        val size: Int,
        val dataCodewords: Int,
        val ecCodewords: Int,
        val alignmentCenter: Int?
    )

    // Single-block ECC-L specs for QR Versions 1..4 (capacity in bytes: 17, 32, 53, 78)
    private val VERSION_SPECS = listOf(
        VersionSpec(version = 1, size = 21, dataCodewords = 19, ecCodewords = 7, alignmentCenter = null),
        VersionSpec(version = 2, size = 25, dataCodewords = 34, ecCodewords = 10, alignmentCenter = 18),
        VersionSpec(version = 3, size = 29, dataCodewords = 55, ecCodewords = 15, alignmentCenter = 22),
        VersionSpec(version = 4, size = 33, dataCodewords = 80, ecCodewords = 20, alignmentCenter = 26)
    )

    // Format info bits (15-bit BCH-encoded, masked with 0x5412) for ECC Level L (01) and masks 0..7
    private val FORMAT_INFO_L = intArrayOf(
        0x77C4, 0x72F3, 0x7DAA, 0x789D, 0x662F, 0x6318, 0x6C41, 0x6976
    )

    fun encode(payload: String): Array<BooleanArray>? {
        val raw = payload.trim().toByteArray(StandardCharsets.UTF_8)
        if (raw.isEmpty()) return null
        val bytes = if (raw.size > 78) raw.copyOf(78) else raw
        val spec = VERSION_SPECS.firstOrNull { bytes.size + 2 <= it.dataCodewords } ?: return null

        val dataBits = ArrayList<Boolean>(spec.dataCodewords * 8)
        appendBits(dataBits, 0b0100, 4) // Byte mode indicator
        appendBits(dataBits, bytes.size, 8) // Char count indicator (Versions 1..9)
        for (b in bytes) {
            appendBits(dataBits, b.toInt() and 0xFF, 8)
        }
        val maxDataBits = spec.dataCodewords * 8
        val terminator = minOf(4, maxDataBits - dataBits.size)
        appendBits(dataBits, 0, terminator)
        while (dataBits.size % 8 != 0) {
            dataBits.add(false)
        }

        val dataCodewords = IntArray(spec.dataCodewords)
        var cwIdx = 0
        var bitIdx = 0
        while (bitIdx < dataBits.size && cwIdx < dataCodewords.size) {
            var value = 0
            for (i in 0 until 8) {
                value = (value shl 1) or if (dataBits[bitIdx + i]) 1 else 0
            }
            dataCodewords[cwIdx++] = value
            bitIdx += 8
        }
        val padBytes = intArrayOf(0xEC, 0x11)
        var padI = 0
        while (cwIdx < dataCodewords.size) {
            dataCodewords[cwIdx++] = padBytes[padI % 2]
            padI++
        }

        val ecCodewords = computeReedSolomon(dataCodewords, spec.ecCodewords)
        val allCodewords = IntArray(dataCodewords.size + ecCodewords.size)
        System.arraycopy(dataCodewords, 0, allCodewords, 0, dataCodewords.size)
        System.arraycopy(ecCodewords, 0, allCodewords, dataCodewords.size, ecCodewords.size)

        val size = spec.size
        val modules = Array(size) { BooleanArray(size) }
        val isFunction = Array(size) { BooleanArray(size) }

        drawFinderPattern(modules, isFunction, 0, 0)
        drawFinderPattern(modules, isFunction, size - 7, 0)
        drawFinderPattern(modules, isFunction, 0, size - 7)

        spec.alignmentCenter?.let { center ->
            drawAlignmentPattern(modules, isFunction, center, center)
        }

        // Timing patterns
        for (i in 8 until size - 8) {
            val dark = i % 2 == 0
            setFunctionModule(modules, isFunction, i, 6, dark)
            setFunctionModule(modules, isFunction, 6, i, dark)
        }

        // Dark module
        setFunctionModule(modules, isFunction, 8, size - 8, true)

        // Reserve format info strips so data placement skips them
        reserveFormatInfo(isFunction, size)

        // Place data + ECC bits in upward/downward zig-zag columns
        var dataBitPos = 0
        val totalBits = allCodewords.size * 8
        var right = size - 1
        while (right >= 1) {
            if (right == 6) right--
            for (vert in 0 until size) {
                for (j in 0 until 2) {
                    val x = right - j
                    val upward = ((right + 1) and 2) == 0
                    val y = if (upward) size - 1 - vert else vert
                    if (!isFunction[y][x] && dataBitPos < totalBits) {
                        val cw = allCodewords[dataBitPos ushr 3]
                        val bit = ((cw ushr (7 - (dataBitPos and 7))) and 1) != 0
                        modules[y][x] = bit
                        dataBitPos++
                    }
                }
            }
            right -= 2
        }

        // Apply Mask 0: (x + y) % 2 == 0 for crisp predictable readability
        val mask = 0
        for (y in 0 until size) {
            for (x in 0 until size) {
                if (!isFunction[y][x] && ((x + y) % 2 == 0)) {
                    modules[y][x] = !modules[y][x]
                }
            }
        }

        drawFormatInfo(modules, isFunction, size, FORMAT_INFO_L[mask])
        return modules
    }

    private fun appendBits(target: MutableList<Boolean>, value: Int, bitCount: Int) {
        for (i in bitCount - 1 downTo 0) {
            target.add(((value ushr i) and 1) != 0)
        }
    }

    private fun setFunctionModule(
        modules: Array<BooleanArray>,
        isFunction: Array<BooleanArray>,
        x: Int,
        y: Int,
        isDark: Boolean
    ) {
        if (y in modules.indices && x in modules[0].indices) {
            modules[y][x] = isDark
            isFunction[y][x] = true
        }
    }

    private fun drawFinderPattern(
        modules: Array<BooleanArray>,
        isFunction: Array<BooleanArray>,
        startX: Int,
        startY: Int
    ) {
        for (dy in -1..7) {
            for (dx in -1..7) {
                val x = startX + dx
                val y = startY + dy
                if (y !in modules.indices || x !in modules[0].indices) continue
                val inBox = dx in 0..6 && dy in 0..6
                val isDark = inBox && (
                    dx == 0 || dx == 6 || dy == 0 || dy == 6 ||
                        (dx in 2..4 && dy in 2..4)
                    )
                setFunctionModule(modules, isFunction, x, y, isDark)
            }
        }
    }

    private fun drawAlignmentPattern(
        modules: Array<BooleanArray>,
        isFunction: Array<BooleanArray>,
        centerX: Int,
        centerY: Int
    ) {
        for (dy in -2..2) {
            for (dx in -2..2) {
                val dist = maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy))
                setFunctionModule(modules, isFunction, centerX + dx, centerY + dy, dist != 1)
            }
        }
    }

    private fun reserveFormatInfo(isFunction: Array<BooleanArray>, size: Int) {
        for (i in 0..8) {
            if (i != 6) {
                isFunction[8][i] = true
                isFunction[i][8] = true
            }
        }
        for (i in 0..7) {
            isFunction[8][size - 1 - i] = true
            isFunction[size - 1 - i][8] = true
        }
    }

    private fun drawFormatInfo(
        modules: Array<BooleanArray>,
        isFunction: Array<BooleanArray>,
        size: Int,
        formatBits: Int
    ) {
        // Primary copy around top-left finder
        for (i in 0..5) setFunctionModule(modules, isFunction, 8, i, ((formatBits ushr i) and 1) != 0)
        setFunctionModule(modules, isFunction, 8, 7, ((formatBits ushr 6) and 1) != 0)
        setFunctionModule(modules, isFunction, 8, 8, ((formatBits ushr 7) and 1) != 0)
        setFunctionModule(modules, isFunction, 7, 8, ((formatBits ushr 8) and 1) != 0)
        for (i in 9..14) setFunctionModule(modules, isFunction, 14 - i, 8, ((formatBits ushr i) and 1) != 0)

        // Secondary copy around top-right and bottom-left finders
        for (i in 0..7) setFunctionModule(modules, isFunction, size - 1 - i, 8, ((formatBits ushr i) and 1) != 0)
        for (i in 8..14) setFunctionModule(modules, isFunction, 8, size - 15 + i, ((formatBits ushr i) and 1) != 0)
        setFunctionModule(modules, isFunction, 8, size - 8, true)
    }

    // GF(256) multiplication with QR primitive polynomial x^8 + x^4 + x^3 + x^2 + 1 (0x11D)
    private fun gfMultiply(a: Int, b: Int): Int {
        var x = a
        var y = b
        var res = 0
        while (y > 0) {
            if ((y and 1) != 0) res = res xor x
            x = x shl 1
            if ((x and 0x100) != 0) x = x xor 0x11D
            y = y ushr 1
        }
        return res
    }

    private fun computeReedSolomon(data: IntArray, degree: Int): IntArray {
        val generator = IntArray(degree)
        generator[degree - 1] = 1
        var root = 1
        for (i in 0 until degree) {
            for (j in 0 until degree) {
                generator[j] = gfMultiply(generator[j], root)
                if (j + 1 < degree) {
                    generator[j] = generator[j] xor generator[j + 1]
                }
            }
            root = gfMultiply(root, 0x02)
        }
        val remainder = IntArray(degree)
        for (b in data) {
            val factor = (b and 0xFF) xor remainder[0]
            System.arraycopy(remainder, 1, remainder, 0, degree - 1)
            remainder[degree - 1] = 0
            for (i in 0 until degree) {
                remainder[i] = remainder[i] xor gfMultiply(generator[i], factor)
            }
        }
        return remainder
    }
}
