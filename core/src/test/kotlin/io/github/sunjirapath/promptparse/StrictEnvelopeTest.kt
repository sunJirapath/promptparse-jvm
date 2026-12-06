package io.github.sunjirapath.promptparse

import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Post-merge review round 2 (P2): strict parsing must decode the whole payload as TLV, not only end in a valid CRC tag.
 *
 * The existing "trailing bytes" and "truncated value" checks in ParseModesTest use fixtures without a `6304` header,
 * so `validateCrc` rejects them before TLV decoding runs and they pass even if strict decoding is turned off. Here the
 * CRC is valid and an earlier tag looks like a CRC tag, so a lenient decode would stop at the malformed bytes with a
 * `63`/length-4 tag last and accept the payload.
 */
class StrictEnvelopeTest {
    @ParameterizedTest
    @ValueSource(
        strings = [
            "1", // a dangling byte: "16304..." reads as tag 16 with a length that runs past the end
            "01ZZ", // a non-numeric length
            "0X", // a non-numeric tag id
        ],
    )
    fun `strict rejects malformed TLV between an embedded CRC-like tag and a valid final CRC`(junk: String) {
        val body = "000201" + "6304ABCD" + junk + "6304"
        val payload = body + Tlv.checksum(body)

        // the envelope alone looks fine: the final CRC is valid and lenient parsing keeps the tags before the junk
        assertTrue(PromptParse.validateCrc(payload))
        assertEquals(listOf("00"), PromptParse.parse(payload)!!.tags.map { it.id })

        assertNull(PromptParse.parse(payload, strict = true))
        assertNull(PromptParse.parse(payload, strict = true, subTags = false))
    }
}
