package com.fsck.k9.mail.internet

import assertk.assertThat
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isLessThan
import assertk.assertions.isLessThanOrEqualTo
import assertk.assertions.isNull
import assertk.assertions.isTrue
import java.io.ByteArrayOutputStream
import org.junit.Test

class ReplyHeadersTest {
    @Test
    fun `a well formed Message-ID is kept as it is`() {
        assertThat(ReplyHeaders.inReplyTo("<1234.ada@example.org>")).isEqualTo("<1234.ada@example.org>")
    }

    @Test
    fun `a Message-ID without angle brackets gets them`() {
        assertThat(ReplyHeaders.inReplyTo("1234.ada@example.org")).isEqualTo("<1234.ada@example.org>")
    }

    @Test
    fun `a Message-ID broken over two lines is joined`() {
        assertThat(ReplyHeaders.inReplyTo("<1234.ada\r\n @example.org>")).isEqualTo("<1234.ada@example.org>")
    }

    @Test
    fun `letters a header may not carry are left out of a Message-ID`() {
        assertThat(ReplyHeaders.inReplyTo("<1234.tomás\u0007@example.org>")).isEqualTo("<1234.toms@example.org>")
    }

    @Test
    fun `no Message-ID gives no In-Reply-To`() {
        assertThat(ReplyHeaders.inReplyTo(null)).isNull()
        assertThat(ReplyHeaders.inReplyTo(" \r\n ")).isNull()
    }

    @Test
    fun `References are the original's, then its Message-ID, a space between each`() {
        val references = ReplyHeaders.references(
            arrayOf("<first@example.org>\r\n\t<second@example.org>", "<third@example.org>"),
            "<fourth@example.org>",
        )

        assertThat(references)
            .isEqualTo("<first@example.org> <second@example.org> <third@example.org> <fourth@example.org>")
    }

    @Test
    fun `References of a first reply are the Message-ID alone`() {
        val first = "<first@example.org>"
        assertThat(ReplyHeaders.references(emptyArray<String>(), first)).isEqualTo(first)
        assertThat(ReplyHeaders.references(null, "<first@example.org>")).isEqualTo("<first@example.org>")
        assertThat(ReplyHeaders.references(null, null)).isNull()
    }

    @Test
    fun `the Message-ID is not listed twice when the original already ends with it`() {
        val references = ReplyHeaders.references(
            arrayOf("<first@example.org> <second@example.org>"),
            "<second@example.org>",
        )

        assertThat(references).isEqualTo("<first@example.org> <second@example.org>")
    }

    @Test
    fun `short References stay on one line`() {
        assertThat(ReplyHeaders.foldReferences("<first@example.org>\t<second@example.org>"))
            .isEqualTo("<first@example.org> <second@example.org>")
    }

    @Test
    fun `long References are folded between ids and pass the header check`() {
        val ids = (1..12).map { "<message$it.conversation@mail.example.org>" }

        val folded = ReplyHeaders.foldReferences(ids.joinToString(" "))

        MimeHeaderChecker.checkHeader("References", folded)
        assertThat(folded.replace("\r\n", "")).isEqualTo(ids.joinToString(" "))
        val lines = "References: $folded".split("\r\n")
        for (line in lines) {
            assertThat(line.length).isLessThanOrEqualTo(78)
        }
        assertThat(lines.drop(1).all { it.startsWith(" <") }).isTrue()
    }

    @Test
    fun `too many References keep the first and the newest`() {
        val ids = (1..60).map { "<message$it.conversation@mail.example.org>" }

        val folded = ReplyHeaders.foldReferences(ids.joinToString(" "))

        MimeHeaderChecker.checkHeader("References", folded)
        val kept = folded.replace("\r\n", "").split(" ")
        assertThat(folded.replace("\r\n", "").length).isLessThan(985)
        assertThat(kept.first()).isEqualTo(ids.first())
        assertThat(kept.last()).isEqualTo(ids.last())
        assertThat(kept.drop(1)).isEqualTo(ids.takeLast(kept.size - 1))
    }

    @Test
    fun `References too long to cut between ids do not fail`() {
        // The cut used to look for the next angle bracket and fail when there was none.
        val oneLongId = "<" + "a".repeat(1200) + "@example.org>"

        assertThat(ReplyHeaders.foldReferences(oneLongId)).isEmpty()
        assertThat(ReplyHeaders.foldReferences("<first@example.org> " + "a".repeat(1200)))
            .isEqualTo("<first@example.org>")
    }

    @Test
    fun `a built message writes its References folded and leaves an empty one out`() {
        val ids = (1..12).map { "<message$it.conversation@mail.example.org>" }
        val message = MimeMessage.create()

        message.setInReplyTo(ids.last())
        message.setReferences(ids.joinToString(" "))

        val written = ByteArrayOutputStream().also { message.writeHeaderTo(it) }.toString()
        for (line in written.split("\r\n")) {
            assertThat(line.length).isLessThanOrEqualTo(78)
        }
        assertThat(written.replace("\r\n ", " ")).isEqualTo(
            "In-Reply-To: ${ids.last()}\r\nReferences: ${ids.joinToString(" ")}\r\n",
        )

        message.setReferences(" ")
        assertThat(message.getHeader("References").size).isEqualTo(0)
    }
}
