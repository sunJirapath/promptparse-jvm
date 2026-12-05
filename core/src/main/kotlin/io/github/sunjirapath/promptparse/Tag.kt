package io.github.sunjirapath.promptparse

import java.util.Collections

/**
 * One TLV element: a 2-digit [id], its [value] and, for template tags such as 29 and 30, the
 * [subTags] the value decodes to.
 *
 * Immutable. When [subTags] is not empty, [value] must be exactly their encoding, so the two can
 * never disagree. The TLV length is not stored: it is the UTF-8 byte length of [value] and is at
 * most 99.
 *
 * An unpaired UTF-16 surrogate in [value] is accepted and counted as U+FFFD (3 bytes) in both the length and
 * the CRC, like the reference implementation, so such a payload round-trips through this library. A consumer
 * that encodes the string with `String.getBytes(UTF_8)` writes `?` (1 byte) instead and would disagree on
 * length and CRC. `PromptPay.billPayment` rejects unpaired surrogates in its references; code that builds a [Tag]
 * or a slip payload directly should do the same for untrusted text.
 *
 * @throws IllegalArgumentException if [id] is not 2 ASCII digits, [value] is longer than 99 UTF-8
 *   bytes, or [subTags] do not encode to [value].
 */
public class Tag
    @JvmOverloads
    public constructor(
        public val id: String,
        public val value: String,
        subTags: List<Tag> = emptyList(),
    ) {
        /** Sub-tags of a template tag, or an empty list. Unmodifiable. */
        public val subTags: List<Tag> = Collections.unmodifiableList(ArrayList(subTags))

        init {
            require(Tlv.isTagId(id)) { "Tag id must be 2 ASCII digits" }
            val length = Tlv.utf8Length(value)
            require(length <= MAX_VALUE_LENGTH) {
                "Value of tag $id is $length UTF-8 bytes; a TLV length holds at most $MAX_VALUE_LENGTH"
            }
            require(this.subTags.isEmpty() || Tlv.encode(this.subTags) == value) {
                "Value of tag $id does not match the encoding of its sub-tags"
            }
        }

        override fun equals(other: Any?): Boolean =
            this === other || (other is Tag && id == other.id && value == other.value && subTags == other.subTags)

        override fun hashCode(): Int = (id.hashCode() * 31 + value.hashCode()) * 31 + subTags.hashCode()

        override fun toString(): String =
            if (subTags.isEmpty()) "Tag(id=$id, value=$value)" else "Tag(id=$id, subTags=$subTags)"

        public companion object {
            /** A tag whose sub-tags are derived from [value] by the same rule [PromptParse.parse] uses. */
            @JvmStatic
            public fun of(
                id: String,
                value: String,
            ): Tag = Tag(id, value, Tlv.deriveSubTags(value))

            /**
             * A template tag whose value is the encoding of [subTags]. Its children are re-derived as
             * in [of]: one level only, and no children when any encoded child has an empty value.
             */
            @JvmStatic
            public fun template(
                id: String,
                subTags: List<Tag>,
            ): Tag = of(id, Tlv.encode(subTags))
        }
    }

/** Known fields must be unambiguous when payment-field validation is requested. */
internal fun hasUniqueTagIds(
    tags: List<Tag>,
    vararg ids: String,
): Boolean {
    val seen = HashSet<String>()
    return tags.all { it.id !in ids || seen.add(it.id) }
}
