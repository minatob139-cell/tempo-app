package com.tempo.planner.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class MessagingTest {
    private fun c(name: String, number: String = "6944000000") = Contact(name, name, listOf(Contact.Phone(number, mobile = true)))
    private val book = listOf(c("Μαρία Ιωάννου"), c("Νίκος Παπαδόπουλος"), c("Eleni Kosta"), c("Μαμά"))

    /** (name, body, app) after settling the name against [book]. */
    private fun heard(text: String): Triple<String, String, MessageApp> {
        val r = Messaging.parse(text) ?: throw AssertionError("\"$text\" is not a message")
        val s = Messaging.split(r, book) ?: throw AssertionError("\"$text\": no contact in \"${r.rest}\"")
        return Triple(s.name, s.body, r.app)
    }

    @Test fun english() {
        assertEquals(Triple("Maria", "I'm running late", MessageApp.SMS), heard("Text Maria I'm running late"))
        assertEquals(Triple("Maria", "I'm running late", MessageApp.SMS), heard("Text Maria that I'm running late"))
        assertEquals(Triple("Nikos", "Call me when you land", MessageApp.SMS), heard("Send a message to Nikos saying call me when you land"))
        assertEquals(Triple("Eleni", "See you at 5", MessageApp.SMS), heard("Send Eleni a text saying see you at 5"))
        assertEquals(Triple("mum", "I'll be home at 9", MessageApp.SMS), heard("Message my mum I'll be home at 9"))
        assertEquals(Triple("Nikos Papadopoulos", "On my way", MessageApp.SMS), heard("Text Nikos Papadopoulos on my way"))
        assertEquals(Triple("Maria", "Ok", MessageApp.SMS), heard("Text Maria: ok"))
    }

    @Test fun greek() {
        assertEquals(Triple("Μαρία", "Αργώ", MessageApp.SMS), heard("Στείλε μήνυμα στη Μαρία ότι αργώ"))
        assertEquals(Triple("Νίκο", "Θα αργήσω 10 λεπτά", MessageApp.SMS), heard("Στείλε στον Νίκο μήνυμα ότι θα αργήσω 10 λεπτά"))
        assertEquals(Triple("Μαρία", "Έρχομαι", MessageApp.SMS), heard("Γράψε στη Μαρία πως έρχομαι"))
        assertEquals(Triple("μαμά", "Είμαι καλά", MessageApp.SMS), heard("Στείλε sms στη μαμά ότι είμαι καλά"))
        assertEquals(Triple("Nikos", "Αργώ", MessageApp.SMS), heard("Στείλε μήνυμα στον Nikos ότι αργώ"))
    }

    @Test fun whatsappAndViber() {
        assertEquals(Triple("Maria", "I'm late", MessageApp.WHATSAPP), heard("WhatsApp Maria I'm late"))
        assertEquals(Triple("Maria", "I'm late", MessageApp.WHATSAPP), heard("Send a WhatsApp to Maria that I'm late"))
        assertEquals(Triple("Νίκο", "Αργώ", MessageApp.VIBER), heard("Στείλε viber στον Νίκο ότι αργώ"))
        assertEquals(Triple("Μαρία", "Αργώ", MessageApp.WHATSAPP), heard("Στείλε μήνυμα στο WhatsApp στη Μαρία ότι αργώ"))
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

    @Test fun international() {
        assertEquals("306944123456", Messaging.international("694 412 3456"))
        assertEquals("306944123456", Messaging.international("+30 694 412 3456"))
        assertEquals("447700900123", Messaging.international("0044 7700 900123"))
        assertNotNull(Messaging.parse("text Maria hi"))
    }
}
