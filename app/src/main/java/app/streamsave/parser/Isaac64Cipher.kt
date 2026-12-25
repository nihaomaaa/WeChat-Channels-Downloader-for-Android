package app.streamsave.parser

/**
 * Pure-Kotlin implementation of WeChat Channels' 64-bit ISAAC stream cipher (`WxIsaac64`),
 * matching Bob Jenkins' `isaac64` specification and `wx_channels_download` / `WeKit`.
 *
 * Used when a Tencent stream carries a decimal unsigned-64-bit `decodeKey` encrypting the
 * first 131,072 bytes (128 KiB) via XOR with big-endian 64-bit `rand64()` blocks.
 */
object Isaac64Cipher {
    const val DEFAULT_MASK_BYTES = 131_072
    private const val RANDSIZL = 8
    private const val RANDSIZ = 1 shl RANDSIZL
    private const val GOLDEN_RATIO = -0x61c8864680b583edL // 0x9e3779b97f4a7c13UL

    fun parseDecodeKey(decodeKey: String): ULong? =
        decodeKey.trim().takeIf { it.isNotEmpty() }?.toULongOrNull()

    fun generateKeystream(decodeKey: String, length: Int = DEFAULT_MASK_BYTES): ByteArray {
        val seed = parseDecodeKey(decodeKey) ?: return ByteArray(0)
        return generateKeystream(seed, length)
    }

    fun generateKeystream(encKey: ULong, length: Int = DEFAULT_MASK_BYTES): ByteArray {
        if (length <= 0) return ByteArray(0)
        val state = State(encKey.toLong())
        val out = ByteArray(length)
        var offset = 0
        while (offset < length) {
            val word = state.nextRand64()
            val remaining = minOf(8, length - offset)
            for (i in 0 until remaining) {
                out[offset + i] = ((word ushr (56 - i * 8)) and 0xFFL).toByte()
            }
            offset += remaining
        }
        return out
    }

    private class State(encKey: Long) {
        private val randrsl = LongArray(RANDSIZ)
        private val mm = LongArray(RANDSIZ)
        private var randcnt = 0
        private var aa = 0L
        private var bb = 0L
        private var cc = 0L

        init {
            randrsl[0] = encKey
            randInit()
        }

        fun nextRand64(): Long {
            if (randcnt-- == 0) {
                isaac64()
                randcnt = RANDSIZ - 1
            }
            return randrsl[randcnt]
        }

        private fun randInit() {
            val x = LongArray(8) { GOLDEN_RATIO }
            repeat(4) { mix(x) }
            for (i in 0 until RANDSIZ step 8) {
                for (j in 0 until 8) x[j] = x[j] + randrsl[i + j]
                mix(x)
                for (j in 0 until 8) mm[i + j] = x[j]
            }
            for (i in 0 until RANDSIZ step 8) {
                for (j in 0 until 8) x[j] = x[j] + mm[i + j]
                mix(x)
                for (j in 0 until 8) mm[i + j] = x[j]
            }
            isaac64()
            randcnt = RANDSIZ
        }

        private fun isaac64() {
            var a = aa
            cc += 1L
            var b = bb + cc
            val half = RANDSIZ / 2
            var m = 0
            var m2 = half
            var r = 0
            while (m < half) {
                run {
                    val x = mm[m]
                    a = (a xor (a shl 21)).inv() + mm[m2++]
                    val y = ind(mm, x) + a + b
                    mm[m++] = y
                    b = ind(mm, y ushr RANDSIZL) + x
                    randrsl[r++] = b
                }
                run {
                    val x = mm[m]
                    a = (a xor (a ushr 5)) + mm[m2++]
                    val y = ind(mm, x) + a + b
                    mm[m++] = y
                    b = ind(mm, y ushr RANDSIZL) + x
                    randrsl[r++] = b
                }
                run {
                    val x = mm[m]
                    a = (a xor (a shl 12)) + mm[m2++]
                    val y = ind(mm, x) + a + b
                    mm[m++] = y
                    b = ind(mm, y ushr RANDSIZL) + x
                    randrsl[r++] = b
                }
                run {
                    val x = mm[m]
                    a = (a xor (a ushr 33)) + mm[m2++]
                    val y = ind(mm, x) + a + b
                    mm[m++] = y
                    b = ind(mm, y ushr RANDSIZL) + x
                    randrsl[r++] = b
                }
            }
            m2 = 0
            while (m2 < half) {
                run {
                    val x = mm[m]
                    a = (a xor (a shl 21)).inv() + mm[m2++]
                    val y = ind(mm, x) + a + b
                    mm[m++] = y
                    b = ind(mm, y ushr RANDSIZL) + x
                    randrsl[r++] = b
                }
                run {
                    val x = mm[m]
                    a = (a xor (a ushr 5)) + mm[m2++]
                    val y = ind(mm, x) + a + b
                    mm[m++] = y
                    b = ind(mm, y ushr RANDSIZL) + x
                    randrsl[r++] = b
                }
                run {
                    val x = mm[m]
                    a = (a xor (a shl 12)) + mm[m2++]
                    val y = ind(mm, x) + a + b
                    mm[m++] = y
                    b = ind(mm, y ushr RANDSIZL) + x
                    randrsl[r++] = b
                }
                run {
                    val x = mm[m]
                    a = (a xor (a ushr 33)) + mm[m2++]
                    val y = ind(mm, x) + a + b
                    mm[m++] = y
                    b = ind(mm, y ushr RANDSIZL) + x
                    randrsl[r++] = b
                }
            }
            bb = b
            aa = a
        }

        private fun ind(mem: LongArray, x: Long): Long =
            mem[((x ushr 3) and (RANDSIZ - 1).toLong()).toInt()]

        private fun mix(x: LongArray) {
            x[0] -= x[4]; x[5] = x[5] xor (x[7] ushr 9); x[7] += x[0]
            x[1] -= x[5]; x[6] = x[6] xor (x[0] shl 9); x[0] += x[1]
            x[2] -= x[6]; x[7] = x[7] xor (x[1] ushr 23); x[1] += x[2]
            x[3] -= x[7]; x[0] = x[0] xor (x[2] shl 15); x[2] += x[3]
            x[4] -= x[0]; x[1] = x[1] xor (x[3] ushr 14); x[3] += x[4]
            x[5] -= x[1]; x[2] = x[2] xor (x[4] shl 20); x[4] += x[5]
            x[6] -= x[2]; x[3] = x[3] xor (x[5] ushr 17); x[5] += x[6]
            x[7] -= x[3]; x[4] = x[4] xor (x[6] shl 14); x[6] += x[7]
        }
    }
}
