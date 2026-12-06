package com.tempo.planner.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class MessagingTest {
    private fun c(name: String, number: String = "6944000000") = Contact(name, name, listOf(Contact.Phone(number, mobile = true)))
    private val book = listOf(c("Μαρία Ιωάννου"), c("Νίκος Παπαδόπουλος"), c("Eleni Kosta"), c("Μαμά"))

    /** (name, body) after settling the name against [book]. */
    private fun heard(text: String): Pair<String, String> {
        val r = Messaging.parse(text) ?: throw AssertionError("\"$text\" is not a message")
        val s = Messaging.split(r, book) ?: throw AssertionError("\"$text\": no contact in \"${r.rest}\"")
        return s.name to s.body
    }

    @Test fun english() {
        assertEquals(Pair("Maria", "I'm running late"), heard("Text Maria I'm running late"))
        assertEquals(Pair("Maria", "I'm running late"), heard("Text Maria that I'm running late"))
        assertEquals(Pair("Nikos", "Call me when you land"), heard("Send a message to Nikos saying call me when you land"))
        assertEquals(Pair("Eleni", "See you at 5"), heard("Send Eleni a text saying see you at 5"))
        assertEquals(Pair("mum", "I'll be home at 9"), heard("Message my mum I'll be home at 9"))
        assertEquals(Pair("Nikos Papadopoulos", "On my way"), heard("Text Nikos Papadopoulos on my way"))
        assertEquals(Pair("Maria", "Ok"), heard("Text Maria: ok"))
    }

    @Test fun greek() {
        assertEquals(Pair("Μαρία", "Αργώ"), heard("Στείλε μήνυμα στη Μαρία ότι αργώ"))
        assertEquals(Pair("Νίκο", "Θα αργήσω 10 λεπτά"), heard("Στείλε στον Νίκο μήνυμα ότι θα αργήσω 10 λεπτά"))
        assertEquals(Pair("Μαρία", "Έρχομαι"), heard("Γράψε στη Μαρία πως έρχομαι"))
        assertEquals(Pair("μαμά", "Είμαι καλά"), heard("Στείλε sms στη μαμά ότι είμαι καλά"))
        assertEquals(Pair("Nikos", "Αργώ"), heard("Στείλε μήνυμα στον Nikos ότι αργώ"))
    }

    @Test fun smsOnly() {
        // WhatsApp / Viber are not supported: those words never start a message.
        assertNull(Messaging.parse("WhatsApp Maria I'm late"))
        assertNull(Messaging.parse("Send a WhatsApp to Maria that I'm late"))
        assertNull(Messaging.parse("Στείλε viber στον Νίκο ότι αργώ"))
        assertEquals("Text to Maria: \"Hi\". Shall I send it?", Messaging.confirmSpeech(c("Maria"), "Hi", greek = false))
    }

    @Test fun messageWordInsideTheBodyStays() {
        assertEquals("Πήρα το μήνυμά σου", heard("Στείλε μήνυμα στη Μαρία ότι πήρα το μήνυμά σου").second)
    }

    @Test fun noBodyYet() {
        val r = Messaging.parse("Text Maria")!!
        assertEquals("", Messaging.split(r, book)!!.body)
    }

    @Test fun notMessages() {
        listOf("Call Maria", "Στείλε στον Νίκο το αρχείο", "Send the report to Maria on Friday", "What's next?",
            "Remind me to text Maria at 5", "Dentist tomorrow at 10am", "Θύμισέ μου να στείλω μήνυμα στη Μαρία αύριο")
            .forEach { assertNull(it, Messaging.parse(it)) }
        assertNull(Calling.parse("Text Maria I'm running late"))
    }

    @Test fun unknownPerson() {
        assertNull(Messaging.split(Messaging.parse("Text Petros hello")!!, book))
    }

    @Test fun plainTextStillWorks() {
        assertNotNull(Messaging.parse("text Maria hi"))
    }
}
