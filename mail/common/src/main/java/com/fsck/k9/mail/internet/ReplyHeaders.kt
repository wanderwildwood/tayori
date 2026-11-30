package com.fsck.k9.mail.internet

/**
 * The two header fields that tie a reply to the message it answers, made from that message's own
 * fields.
 *
 * What another program wrote into a Message-ID or References field is not always what the standard
 * asks for: a line break in the middle, a letter outside ASCII, an id without its angle brackets.
 * Copied as it stands into a message built here, such a value fails the check every built header
 * goes through, and the reply was never made. A new message has neither field, so only replies and
 * forwards were touched.
 */
object ReplyHeaders {
    /**
     * Longest References value kept, as before: 998 characters less the field name, with room to
     * spare for mail servers that count a little differently.
     */
    private const val MAX_REFERENCES_LENGTH = 1000 - 2 - 12 - 1

    /** The line length the mail standard recommends. */
    private const val RECOMMENDED_LINE_LENGTH = 78

    private const val REFERENCES_FIELD_NAME_LENGTH = 12 // "References: "

    private const val CRLF = "\r\n"

    /**
     * The In-Reply-To value for an answer to the message with this Message-ID field, or null when
     * the field holds nothing that can be used.
     */
    @JvmStatic
    fun inReplyTo(messageId: String?): String? {
        val id = messageId?.let(::tokens)?.joinToString(separator = "") ?: return null
        return when {
            id.isEmpty() -> null
            '<' in id || '>' in id -> id
            else -> "<$id>"
        }
    }

    /**
     * The References value for an answer: what the answered message's own References fields held,
     * then its Message-ID (as [inReplyTo] gives it). Null when there is neither.
     */
    @JvmStatic
    fun references(originalReferences: Array<String>?, inReplyTo: String?): String? {
        val ids = originalReferences.orEmpty().flatMap(::tokens).toMutableList()
        if (inReplyTo != null && ids.lastOrNull() != inReplyTo) {
            ids += tokens(inReplyTo)
        }

        return ids.joinToString(separator = " ").takeIf { it.isNotEmpty() }
    }

    /**
     * A References value as it goes into the header: no longer than a header may be, and folded so
     * that no line of it runs long. When there are too many ids to keep, the first stays (the start
     * of the conversation) with as many of the newest as fit.
     */
    @JvmStatic
    fun foldReferences(references: String): String {
        val kept = trim(tokens(references))

        return buildString {
            var lineLength = REFERENCES_FIELD_NAME_LENGTH
            for ((index, id) in kept.withIndex()) {
                if (index > 0) {
                    if (lineLength + 1 + id.length > RECOMMENDED_LINE_LENGTH) {
                        append(CRLF)
                        lineLength = 0
                    }
                    append(' ')
                    lineLength++
                }
                append(id)
                lineLength += id.length
            }
        }
    }

    private fun trim(ids: List<String>): List<String> {
        if (joinedLength(ids) < MAX_REFERENCES_LENGTH) return ids

        val first = ids.first()
        val tail = ArrayDeque<String>()
        var total = first.length
        for (id in ids.drop(1).asReversed()) {
            if (total + 1 + id.length >= MAX_REFERENCES_LENGTH) break
            tail.addFirst(id)
            total += 1 + id.length
        }

        // One id longer than a whole header can only be left out.
        return if (total < MAX_REFERENCES_LENGTH) listOf(first) + tail else tail.toList()
    }

    private fun joinedLength(ids: List<String>): Int = ids.sumOf { it.length } + (ids.size - 1).coerceAtLeast(0)

    /** The parts between white space, each with only the characters a header line may carry. */
    private fun tokens(value: String): List<String> {
        return value.split(' ', '\t', '\r', '\n')
            .map { part -> part.filter { it.code in 33..126 } }
            .filter { it.isNotEmpty() }
    }
}
