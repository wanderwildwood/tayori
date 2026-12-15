package com.fsck.k9.ui.messagelist.item

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class AccountLabelTest {
    private fun labels(vararg accounts: Triple<String, String, String>) = AccountLabels.forAccounts(accounts.toList())

    @Test
    fun `accounts on one domain with the address as name get their local parts`() {
        val result = labels(
            Triple("1", "adawhitlock@example.com", "adawhitlock@example.com"),
            Triple("2", "ada@example.com", "ada@example.com"),
            Triple("3", "tomas@example.com", "tomas@example.com"),
        )
        assertEquals(mapOf("1" to "adawhitlock", "2" to "ada", "3" to "tomas"), result)
    }

    @Test
    fun `the same local part on different domains uses the whole address`() {
        val result = labels(Triple("1", "a@x.test", "a@x.test"), Triple("2", "a@y.test", "a@y.test"))
        assertEquals(mapOf("1" to "a@x.test", "2" to "a@y.test"), result)
    }

    @Test
    fun `a name the user gave is kept`() {
        val result = labels(Triple("1", "Work", "me@x.test"), Triple("2", "", "ada@x.test"))
        assertEquals(mapOf("1" to "Work", "2" to "ada"), result)
    }

    @Test
    fun `a long name is cut to fourteen characters with an ellipsis`() {
        val label = AccountLabels.single("Family mail account", "me@x.test")
        assertEquals(14, label.length)
        assertEquals('…', label.last())
    }

    @Test
    fun `a long address is shortened in the middle and keeps its domain`() {
        val result = labels(
            Triple("1", "", "averylongnamehere@x.test"),
            Triple("2", "", "averylongnamehere@y.test"),
        )
        assertEquals("averylongnam…@x.test", result["1"])
        assertEquals("averylongnam…@y.test", result["2"])
    }

    @Test
    fun `one account and an empty name give the part before the at sign`() {
        assertEquals(mapOf("1" to "me"), labels(Triple("1", "", "me@x.test")))
    }

    @Test
    fun `two accounts never print the same`() {
        val result = labels(Triple("1", "Home", "a@x.test"), Triple("2", "home", "b@x.test"), Triple("3", "", "a@x.test"))
        assertEquals(3, result.values.map { it.lowercase() }.toSet().size)
        assertNotEquals(result["1"], result["2"])
    }

    private val identities = listOf("" to "ada@example.com", "" to "tomas@example.org", "" to "project@other.test")

    @Test
    fun `identities on different domains are told apart by domain`() {
        val labels = AccountLabels.forIdentities(identities)
        assertEquals("example.com", labels["ada@example.com"])
        assertEquals("example.org", labels["tomas@example.org"])
    }

    @Test
    fun `identities on one domain are told apart by the part before the at sign`() {
        val labels = AccountLabels.forIdentities(listOf("" to "ada@x.test", "" to "tomas@x.test"))
        assertEquals(mapOf("ada@x.test" to "ada", "tomas@x.test" to "tomas"), labels)
    }

    @Test
    fun `a description the user set wins`() {
        val labels = AccountLabels.forIdentities(listOf("Studio" to "ada@x.test", "ada@y.test" to "ada@y.test"))
        assertEquals("Studio", labels["ada@x.test"])
        assertEquals("y.test", labels["ada@y.test"])
    }

    @Test
    fun `a message is badged by the identity it was sent to, by To or Cc`() {
        val labels = AccountLabels.forIdentities(identities)
        assertEquals("example.org", AccountLabels.badge(listOf("tomas@example.org"), labels, "acct"))
        assertEquals("other.test", AccountLabels.badge(listOf("someone@z.test", "project@other.test"), labels, "acct"))
    }

    @Test
    fun `no matching identity falls back to the account label`() {
        val labels = AccountLabels.forIdentities(identities)
        assertEquals("acct", AccountLabels.badge(listOf("stranger@z.test"), labels, "acct"))
        assertEquals("acct", AccountLabels.badge(emptyList(), labels, "acct"))
    }

    @Test
    fun `matching ignores case and plus tags`() {
        val labels = AccountLabels.forIdentities(identities)
        assertEquals("example.com", AccountLabels.badge(listOf("Ada+news@Example.com"), labels, "acct"))
    }

    @Test
    fun `identities never print the same`() {
        val labels = AccountLabels.forIdentities(listOf("Home" to "a@x.test", "home" to "b@x.test"))
        assertEquals(2, labels.values.map { it.lowercase() }.toSet().size)
    }

    @Test
    fun `one identity gives one label`() {
        assertEquals(mapOf("me@x.test" to "x.test"), AccountLabels.forIdentities(listOf("" to "me@x.test")))
    }

    /** Builds an address from its parts. */
    private fun at(local: String, domain: String) = "$local@$domain"

    @Test
    fun `two mail accounts with one identity each show their account names`() {
        val accounts = listOf(
            Triple("1", "Ada", at("ada.whitlock", "mail.test")),
            Triple("2", "Tomas", at("tomas.reyes", "mail.test")),
        )
        val accountLabels = AccountLabels.forAccounts(accounts)
        val identityLabels = AccountLabels.forAllIdentities(
            accounts.map { (id, _, email) -> id to listOf("" to email) },
            accountLabels,
        )
        fun row(id: String, to: String) =
            AccountLabels.badge(listOf(to), identityLabels.getValue(id), accountLabels.getValue(id))
        assertEquals("Ada", row("1", at("ada.whitlock", "mail.test")))
        assertEquals("Tomas", row("2", at("tomas.reyes", "mail.test")))
    }

    @Test
    fun `an identity label another account also prints gives way to the account name`() {
        val accountLabels = mapOf("1" to "Home", "2" to "Work")
        val identityLabels = AccountLabels.forAllIdentities(
            listOf(
                "1" to listOf("" to at("ada", "mail.test"), "" to at("ada", "studio.test")),
                "2" to listOf("" to at("tomas", "mail.test"), "" to at("tomas", "office.test")),
            ),
            accountLabels,
        )
        fun row(id: String, to: String, accountLabel: String) =
            AccountLabels.badge(listOf(to), identityLabels.getValue(id), accountLabel)
        assertEquals("Home", row("1", at("ada", "mail.test"), "Home"))
        assertEquals("Work", row("2", at("tomas", "mail.test"), "Work"))
        assertEquals("studio.test", row("1", at("ada", "studio.test"), "Home"))
        assertEquals("office.test", row("2", at("tomas", "office.test"), "Work"))
    }

    @Test
    fun `identity labels that no other account prints are kept`() {
        val identityLabels = AccountLabels.forAllIdentities(
            listOf("1" to identities, "2" to listOf("" to at("me", "y.test"))),
            mapOf("1" to "acct", "2" to "me"),
        )
        assertEquals(AccountLabels.forIdentities(identities), identityLabels["1"])
        assertEquals(emptyMap(), identityLabels["2"])
    }

    @Test
    fun `the description the app fills in is not taken for one the user set`() {
        val labels = AccountLabels.forIdentities(
            listOf("Initial identity" to "me@x.test", "" to "me@y.test"),
            ignoredDescriptions = setOf("Initial identity"),
        )
        assertEquals("x.test", labels["me@x.test"])
    }
}
