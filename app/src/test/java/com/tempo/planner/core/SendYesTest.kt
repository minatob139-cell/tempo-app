package com.tempo.planner.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Saying yes to "Send it?" sends the message; anything with a no in it never does. */
class SendYesTest {
    @Test fun commonYesSends() {
        listOf(
            "yes", "Yes.", "YES", "yeah", "Yeah, send it", "yep", "ok", "okay send it", "yes please", "Yes, send it!",
            "send it", "send", "send the message", "sure", "go ahead", "do it", "absolutely", "of course",
            "ναι", "Ναι", "Ναι.", "ναί", "ΝΑΙ", "ναι ναι", "ναι, στείλ' το", "ναι στείλε το", "στείλε το", "στείλ' το",
            "στείλτο", "εντάξει", "εντάξει στείλτο", "Εντάξει, στείλε το", "οκ", "οκ στείλε", "ναι παρακαλώ",
            "αμέ", "μάλιστα", "σίγουρα", "βεβαίως", "φυσικά", "στείλε το μήνυμα",
        ).forEach { assertTrue(it, Messaging.isSendYes(it)) }
    }

    @Test fun negationsNeverSend() {
        listOf(
            "no", "No.", "nope", "don't send it", "okay, don't send it", "yes, wait", "not yet", "cancel", "stop",
            "όχι", "Όχι", "όχι ακόμα", "ναι, περίμενε", "μην το στείλεις", "εντάξει, μη το στείλεις", "άκυρο", "ακύρωσε",
            "σταμάτα", "ναι όχι",
        ).forEach {
            assertFalse(it, Messaging.isSendYes(it))
            assertTrue(it, Messaging.isSendNo(it))
        }
    }

    @Test fun otherSentencesAreNeitherYesNorNo() {
        listOf("what's the weather", "τι καιρό κάνει", "remind me to call mom").forEach {
            assertFalse(it, Messaging.isSendYes(it))
        }
    }

    // ---------- the answer shown live is kept when the speech service drops it ----------
    @Test fun finalTextWins() = assertEquals("yes", Heard.final("yes", "ye"))

    @Test fun emptyFinalFallsBackToLiveText() {
        assertEquals("ναι", Heard.final(null, "ναι"))
        assertEquals("ναι", Heard.final("  ", "ναι"))
        assertNull(Heard.final(null, ""))
    }

    @Test fun noMatchOrTimeoutKeepsLiveText() {
        assertEquals("ναι", Heard.afterError(7, "ναι"))
        assertEquals("yes", Heard.afterError(6, "yes"))
        assertNull(Heard.afterError(7, ""))
    }

    @Test fun realErrorsDoNotUseLiveText() {
        listOf(1, 2, 3, 5, 8, 9, 11).forEach { assertNull("$it", Heard.afterError(it, "yes")) }
    }
}
