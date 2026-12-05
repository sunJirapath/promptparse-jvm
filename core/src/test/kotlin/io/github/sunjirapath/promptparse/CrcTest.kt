package io.github.sunjirapath.promptparse

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CrcTest {
    private val valid = "00020101021229370016A0000006770101110113006680111111153037645802TH540520.15630442BE"

    @Test
    fun `CCITT-FALSE check value`() {
        // The standard check value for CRC-16/CCITT-FALSE (poly 1021, init FFFF).
        assertEquals("29B1", Tlv.checksum("123456789"))
        assertEquals("FFFF", Tlv.checksum(""))
    }

    @Test
    fun `output is uppercase and zero padded`() {
        val padded = Tlv.checksum(LEADING_ZERO_CRC_PAYMENT.dropLast(4))
        assertEquals("05D8", padded)
        assertEquals(4, padded.length)
        assertEquals(padded.uppercase(), padded)
    }

    @Test
    fun `valid payload passes, either hex case`() {
        assertTrue(PromptParse.validateCrc(valid))
        assertTrue(PromptParse.validateCrc(valid.dropLast(4) + "42be"))
    }

    @Test
    fun `changing any single character is detected`() {
        for (i in valid.indices) {
            val c = valid[i]
            val replacement = if (c == 'X') 'Y' else 'X'
            val tampered = valid.substring(0, i) + replacement + valid.substring(i + 1)
            assertFalse(PromptParse.validateCrc(tampered), "tamper at $i")
            assertNull(PromptParse.parse(tampered, strict = true), "strict tamper at $i")
        }
    }

    @Test
    fun `swapping or dropping characters is detected`() {
        assertFalse(PromptParse.validateCrc(valid.removeRange(10, 11)))
        assertFalse(
            PromptParse.validateCrc(valid.substring(0, 20) + valid.substring(21, 22) + valid[20] + valid.substring(22)),
        )
    }

    @Test
    fun `non hex and control characters in the CRC are rejected`() {
        assertFalse(PromptParse.validateCrc(valid.dropLast(4) + "ＦＦＦＦ"))
    }

    @Test
    fun `control characters are not case-folded into hex digits of the CRC`() {
        // 0x10 | 0x20 == '0': a sloppy "or 0x20" comparison accepts a control character where a digit belongs.
        // The CRC of this fixture is 05D8, so it contains a '0' and the substitution below really happens.
        val body = LEADING_ZERO_CRC_PAYMENT.dropLast(4)
        val crc = Tlv.checksum(body)
        assertEquals("05D8", crc)
        assertTrue(PromptParse.validateCrc(body + crc))

        val forgedControl = crc.replace('0', '\u0010')
        assertNotEquals(crc, forgedControl)
        assertFalse(PromptParse.validateCrc(body + forgedControl))
        assertNull(PromptParse.parse(body + forgedControl, strict = true))

        // Every single-character forgery that a sloppy "or 0x20" comparison would let through must be rejected.
        // A genuine lowercase letter is the only substitute that is allowed.
        var forgeries = 0
        for (i in crc.indices) {
            for (code in 0..0x7F) {
                val candidate = code.toChar()
                val expected = crc[i]
                if ((code or 0x20) != (expected.code or 0x20)) continue
                val genuine = candidate == expected || (candidate in 'a'..'f' && candidate.uppercaseChar() == expected)
                val forged = crc.substring(0, i) + candidate + crc.substring(i + 1)
                if (genuine) {
                    assertTrue(PromptParse.validateCrc(body + forged), "genuine variant at $i: ${candidate.code}")
                } else {
                    forgeries++
                    assertFalse(PromptParse.validateCrc(body + forged), "forgery at $i: ${candidate.code}")
                    assertNull(
                        PromptParse.parse(body + forged, strict = true),
                        "strict forgery at $i: ${candidate.code}",
                    )
                }
            }
        }
        // 05D8: '0' -> 0x10, '5' -> 0x15, '8' -> 0x18 (only a digit has a control-character twin at bit 0x20)
        assertEquals(3, forgeries, "the fixture must exercise the forgeries listed above")
    }

    @Test
    fun `validateCrc rejects short, tagless and empty input`() {
        assertFalse(PromptParse.validateCrc(""))
        assertFalse(PromptParse.validateCrc("6304"))
        assertFalse(PromptParse.validateCrc("12345678"))
        assertFalse(PromptParse.validateCrc("6304FFFF"))
        assertTrue(PromptParse.validateCrc("6304" + Tlv.checksum("6304")))
    }

    @Test
    fun `encode always recomputes the CRC`() {
        val qr = PromptParse.parse(valid.dropLast(4) + "0000")!!
        assertEquals(valid, qr.encode())
    }
}
