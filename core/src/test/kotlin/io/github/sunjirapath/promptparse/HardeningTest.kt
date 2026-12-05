package io.github.sunjirapath.promptparse

import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import java.math.BigDecimal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Review round P3: surrogate-safe generators, BOT barcode line endings, and bill-payment length limits. */
class HardeningTest {
    private val biller15 = "099400016550100"
    private val biller13 = "0112233445566"

    /** CRC-16/CCITT-FALSE over what a Java consumer writes with `getBytes(UTF_8)`, independent of Tlv. */
    private fun javaCrc(payloadWithoutCrc: String): String {
        var crc = 0xFFFF
        for (b in payloadWithoutCrc.toByteArray(Charsets.UTF_8)) {
            crc = crc xor ((b.toInt() and 0xFF) shl 8)
            repeat(8) { crc = if (crc and 0x8000 != 0) (crc shl 1) xor 0x1021 else crc shl 1 }
            crc = crc and 0xFFFF
        }
        return "%04X".format(crc)
    }

    @Test
    fun `isWellFormed accepts pairs and rejects every unpaired surrogate`() {
        for (ok in listOf(
            "",
            "abc",
            "ก",
            "😀",
            "a😀b",
            "\uD83D\uDE00\uD83D\uDE00",
        )) {
            assertTrue(isWellFormedUtf16(ok), ok)
        }
        for (bad in listOf(
            "\uD800",
            "\uDC00",
            "a\uD800",
            "\uD800a",
            "\uDC00\uD800",
            "\uD800\uD800",
            "😀\uDE00",
            "\uD83D😀",
        )) {
            assertFalse(isWellFormedUtf16(bad), bad.map { it.code.toString(16) }.toString())
        }
    }

    @ParameterizedTest
    @ValueSource(strings = ["\uD800", "\uDC00", "a\uD800b", "\uD800\uD800", "\uDC00\uD800"])
    fun `billPayment rejects an unpaired surrogate in any reference`(bad: String) {
        assertFailsWith<IllegalArgumentException> { PromptPay.billPayment(biller13, bad) }
        assertFailsWith<IllegalArgumentException> { PromptPay.billPayment(biller13, "X", ref2 = bad) }
        assertFailsWith<IllegalArgumentException> { PromptPay.billPayment(biller13, "X", ref3 = bad) }
    }

    @Test
    fun `well-formed Thai text and emoji are accepted and the CRC matches what Java getBytes writes`() {
        val bill = PromptPay.billPayment(biller13, "สวัสดี😀", ref2 = "ก", ref3 = "😀")
        assertEquals(javaCrc(bill.dropLast(4)), bill.takeLast(4))
        assertEquals("สวัสดี😀", PromptPay.parseBillPayment(bill)!!.ref1)

        val slip = SlipVerify.build("014", "ก😀")
        assertEquals(javaCrc(slip.dropLast(4)), slip.takeLast(4))
        val tm = SlipVerify.buildTrueMoney("ก", "😀", "25012024")
        assertEquals(javaCrc(tm.dropLast(4)), tm.takeLast(4).uppercase())
    }

    @Test
    fun `Tag itself still accepts an unpaired surrogate and counts it as three bytes`() {
        // documented, deliberate (reference parity): the parsers must keep returning a value, never throw
        val tag = Tag.of("59", "\uD800")
        assertEquals(3, Tlv.utf8Length(tag.value))
        assertEquals("5903\uD800", Tlv.encode(listOf(tag)))
        assertNotNull(PromptParse.parse("5903\uD800"))
    }

    @Test
    fun `a bill payment reference fits while the template holds 99 bytes and not one byte more`() {
        // template value = 20 (AID) + 19 (15-digit biller) + 4 + ref1 [+ 4 + ref2]
        PromptPay.billPayment(biller15, "R".repeat(56))
        assertFailsWith<IllegalArgumentException> { PromptPay.billPayment(biller15, "R".repeat(57)) }
        PromptPay.billPayment(biller15, "R".repeat(30), ref2 = "S".repeat(22))
        assertFailsWith<IllegalArgumentException> {
            PromptPay.billPayment(
                biller15,
                "R".repeat(30),
                ref2 = "S".repeat(23),
            )
        }
        // a 13-digit biller leaves two more bytes
        PromptPay.billPayment(biller13, "R".repeat(58))
        assertFailsWith<IllegalArgumentException> { PromptPay.billPayment(biller13, "R".repeat(59)) }
        // the limit is in UTF-8 bytes: 18 Thai characters are 54 bytes, 19 are 57
        PromptPay.billPayment(biller15, "ก".repeat(18))
        assertFailsWith<IllegalArgumentException> { PromptPay.billPayment(biller15, "ก".repeat(19)) }
    }

    @Test
    fun `a barcode that parse accepts can have references too long for the bill payment QR`() {
        val fits = BotBarcode.parse("|$biller15\r${"R".repeat(56)}\r\r0")!!
        assertNotNull(fits.toBillPayment())
        val tooLong = BotBarcode.parse("|$biller15\r${"R".repeat(57)}\r\r0")!!
        assertEquals("R".repeat(57), tooLong.ref1)
        assertFailsWith<IllegalArgumentException> { tooLong.toBillPayment() }
        val twoRefs = BotBarcode.parse("|$biller15\r${"R".repeat(30)}\r${"S".repeat(23)}\r0")!!
        assertFailsWith<IllegalArgumentException> { twoRefs.toBillPayment() }
        val surrogate = BotBarcode.parse("|$biller15\rR\r\uD800\r0")!!
        assertFailsWith<IllegalArgumentException> { surrogate.toBillPayment() }
    }

    private val barcode = "|099400016550100\r123456789012\r670429\r364922"

    @ParameterizedTest
    @ValueSource(strings = ["\n", "\r\n"])
    fun `a barcode drops exactly one trailing line ending`(nl: String) {
        assertEquals(BotBarcode.parse(barcode), BotBarcode.parse(barcode + nl))
        assertNotNull(BotBarcode.parse(barcode + nl))
    }

    @ParameterizedTest
    @ValueSource(strings = ["\n\r\n", "\r\n\r\n", "\n\n", "\r\n\n", "\r\n\r", "\r\r\n", "\n\r"])
    fun `a barcode with two trailing line endings is not accepted`(nl: String) {
        assertNull(BotBarcode.parse(barcode + nl), nl.replace("\r", "\\r").replace("\n", "\\n"))
        assertNull(BotBarcode.parse(barcode + nl, validateFields = true))
    }

    @Test
    fun `barcode round trip through build still works`() {
        val built = BotBarcode.build(biller15, "REF1", "REF2", BigDecimal("12.34"))
        assertEquals(
            "1234",
            BotBarcode
                .parse(built + "\r\n")!!
                .amount!!
                .unscaledValue()
                .toString(),
        )
    }
}
