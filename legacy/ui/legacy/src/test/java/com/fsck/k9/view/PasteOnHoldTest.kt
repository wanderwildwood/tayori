package com.fsck.k9.view

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PasteOnHoldTest {
    private fun offered(
        editable: Boolean = true,
        selectionStart: Int = 0,
        selectionEnd: Int = selectionStart,
        hasClip: Boolean = true,
        androidOffered: Boolean = false,
    ) = PasteOnHold.shouldOffer(editable, selectionStart, selectionEnd, hasClip, androidOffered)

    @Test
    fun `a hold in an empty field with something copied offers Paste`() {
        assertTrue(offered())
    }

    @Test
    fun `a hold in the gap after the words offers Paste at the caret`() {
        assertTrue(offered(selectionStart = 24))
    }

    @Test
    fun `nothing copied, nothing offered`() {
        assertFalse(offered(hasClip = false))
    }

    @Test
    fun `a hold that selected a word leaves the menu to Android`() {
        assertFalse(offered(selectionStart = 4, selectionEnd = 9))
    }

    @Test
    fun `Android's own Paste menu is not doubled`() {
        assertFalse(offered(androidOffered = true))
    }

    @Test
    fun `a field that cannot be written in, or has no caret, offers nothing`() {
        assertFalse(offered(editable = false))
        assertFalse(offered(selectionStart = -1))
    }
}
