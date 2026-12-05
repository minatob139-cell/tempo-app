package com.tempo.planner.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.time.LocalDateTime

class CallingTest {
    private val now = LocalDateTime.of(2026, 12, 4, 15, 0)

    private fun c(name: String, number: String = "69" + name.hashCode().toString().takeLast(8).padStart(8, '0')) =
        Contact(id = name, name = name, phones = listOf(Contact.Phone(number, mobile = true)))

    private val book = listOf(
        c("Νίκος Παπαδόπουλος"),
        c("Μαρία Ιωάννου"),
        c("Maria Papadopoulou"),
        c("Γιώργος"),
        c("Eleni Kosta"),
        c("Χρήστος Λάμπρου"),
        c("Γιάννης"),
        c("Κώστας"),
        c("Δημήτρης"),
        c("Αικατερίνη"),
        c("Μαμά"),
        c("Thanasis"),
        c("Vassilis Angelopoulos"),
        c("Λάμπρος"),
    )

    private fun one(said: String, contacts: List<Contact> = book): Contact {
        val m = Calling.find(said, contacts)
        if (m !is ContactMatch.One) fail("\"$said\" should find one contact, got $m")
        return (m as ContactMatch.One).contact
    }

    private fun name(said: String, contacts: List<Contact> = book) = one(said, contacts).name

    // ---------------- Greek ⇄ English ----------------
    @Test fun englishNameFindsGreekContact() {
        assertEquals("Νίκος Παπαδόπουλος", name("Nikos"))
        assertEquals("Νίκος Παπαδόπουλος", name("Nikos Papadopoulos"))
        assertEquals("Γιώργος", name("Giorgos"))
        assertEquals("Γιώργος", name("Yiorgos"))
        assertEquals("Χρήστος Λάμπρου", name("Christos"))
        assertEquals("Χρήστος Λάμπρου", name("Hristos"))
        assertEquals("Γιάννης", name("Giannis"))
        assertEquals("Γιάννης", name("Yannis"))
        assertEquals("Κώστας", name("Kostas"))
        assertEquals("Κώστας", name("Costas"))
        assertEquals("Δημήτρης", name("Dimitris"))
        assertEquals("Αικατερίνη", name("Aikaterini"))
        assertEquals("Λάμπρος", name("Lambros"))
    }

    @Test fun greekNameFindsEnglishContact() {
        assertEquals("Eleni Kosta", name("Ελένη"))
        assertEquals("Thanasis", name("Θανάσης"))
        assertEquals("Vassilis Angelopoulos", name("Βασίλης"))
        assertEquals("Vassilis Angelopoulos", name("Βασίλη Αγγελόπουλο"))
        assertEquals("Maria Papadopoulou", name("Μαρία Παπαδοπούλου"))
    }

    @Test fun accentsAndCaseDontMatter() {
        assertEquals("Νίκος Παπαδόπουλος", name("ΝΙΚΟΣ"))
        assertEquals("Νίκος Παπαδόπουλος", name("νικος"))
        assertEquals("Eleni Kosta", name("ELENI"))
        assertEquals("Eleni Kosta", name("ελενη"))
    }

    @Test fun greekCaseForms() {
        assertEquals("Νίκος Παπαδόπουλος", name("Νίκο"))
        assertEquals("Νίκος Παπαδόπουλος", name("Νίκου"))
        assertEquals("Νίκος Παπαδόπουλος", name("Niko"))
        assertEquals("Γιάννης", name("Γιάννη"))
        assertEquals("Κώστας", name("Κώστα"))
        assertEquals("Δημήτρης", name("Δημήτρη"))
        assertEquals("Νίκος Παπαδόπουλος", name("Νίκο Παπαδόπουλο"))
        assertEquals("Μαρία Ιωάννου", name("της Μαρίας Ιωάννου"))
    }

    @Test fun nicknames() {
        assertEquals("Γιώργος", name("George"))
        assertEquals("Γιάννης", name("John"))
        assertEquals("Eleni Kosta", name("Helen"))
        assertEquals("Μαμά", name("mum"))
        assertEquals("Μαμά", name("mom"))
        assertEquals("Νίκος Παπαδόπουλος", name("Nick"))
        assertEquals("Αικατερίνη", name("Katerina"))
    }

    @Test fun twoMariasAsksWhich() {
        val m = Calling.find("Maria", book)
        assertTrue("$m", m is ContactMatch.Several)
        assertEquals(setOf("Μαρία Ιωάννου", "Maria Papadopoulou"), (m as ContactMatch.Several).contacts.map { it.name }.toSet())
        // Saying the surname settles it.
        assertEquals("Μαρία Ιωάννου", name("Maria Ioannou"))
        assertEquals("Maria Papadopoulou", name("Μαρία Παπαδοπούλου"))
    }

    @Test fun pickAnswersWhichOne() {
        val choices = (Calling.find("Μαρία", book) as ContactMatch.Several).contacts
        assertEquals(choices[0], Calling.pick("the first one", choices))
        assertEquals(choices[1], Calling.pick("τη δεύτερη", choices))
        assertEquals("Μαρία Ιωάννου", Calling.pick("Ioannou", choices)?.name)
        assertEquals("Maria Papadopoulou", Calling.pick("Παπαδοπούλου", choices)?.name)
        assertNull(Calling.pick("Maria", choices))
    }

    @Test fun samePersonSavedTwiceIsOneChoice() {
        val twice = listOf(c("Nikos", "+30 694 111 2222"), c("Νίκος", "6941112222"))
        assertTrue(Calling.find("Nikos", twice) is ContactMatch.One)
    }

    @Test fun nearMissIsNotSure() {
        val m = Calling.find("Marina", listOf(c("Maria Ioannou")))
        assertTrue("$m", m is ContactMatch.One && !m.sure)
        val exact = Calling.find("Maria", listOf(c("Maria Ioannou"), c("Marina")))
        assertTrue("$exact", exact is ContactMatch.One && exact.sure && exact.contact.name == "Maria Ioannou")
    }

    @Test fun differentNamesDontMatch() {
        assertEquals(ContactMatch.None, Calling.find("Petros", book))
        assertEquals(ContactMatch.None, Calling.find("Στέλιος", book))
        assertEquals(ContactMatch.None, Calling.find("bank", book))
        // Contacts without a number can't be called.
        assertEquals(ContactMatch.None, Calling.find("Anna", listOf(Contact("a", "Anna", emptyList()))))
    }

    @Test fun bestNumber() {
        val p = Contact("x", "X", listOf(Contact.Phone("1"), Contact.Phone("2", mobile = true), Contact.Phone("3", primary = true)))
        assertEquals("3", p.bestNumber)
        assertEquals("2", p.copy(phones = p.phones.dropLast(1)).bestNumber)
    }

    @Test fun soundKeys() {
        assertEquals(Calling.key("Νίκος"), Calling.key("Nikos"))
        assertEquals(Calling.key("Γιώργος"), Calling.key("Giorgos"))
        assertEquals(Calling.key("Χρήστος"), Calling.key("Christos"))
        assertEquals(Calling.key("Κωνσταντίνος"), Calling.key("Konstantinos"))
        assertEquals(Calling.key("Κωνσταντίνος"), Calling.key("Constantinos"))
        assertEquals(Calling.key("Ευάγγελος"), Calling.key("Evangelos"))
        assertEquals(Calling.key("Φίλιππος"), Calling.key("Philippos"))
        assertEquals(Calling.key("Άννα"), Calling.key("Anna"))
        assertEquals(Calling.key("Ξανθή"), Calling.key("Xanthi"))
        assertEquals(Calling.key("Ψαρράς"), Calling.key("Psarras"))
        assertEquals(Calling.key("Θεοδώρου"), Calling.key("Theodorou"))
        assertEquals(Calling.key("Μπάμπης"), Calling.key("Babis"))
        assertEquals(Calling.key("Ντίνος"), Calling.key("Dinos"))
        assertEquals(Calling.key("Τσακίρης"), Calling.key("Tsakiris"))
    }

    // ---------------- understanding "call X" ----------------
    private fun said(text: String): String? = Calling.parse(text, now)?.name

    @Test fun englishCallCommands() {
        assertEquals("Maria", said("Call Maria"))
        assertEquals("Maria", said("call Maria please"))
        assertEquals("Nikos Papadopoulos", said("Phone Nikos Papadopoulos"))
        assertEquals("mum", said("Ring my mum"))
        assertEquals("Maria", said("Give Maria a call"))
        assertEquals("Νίκο", said("Call Νίκο"))
        assertEquals("Maria", said("Hey Vektor, call Maria back"))
        assertEquals("Maria", said("Can you call Maria on her mobile?"))
        assertEquals("bank", said("Call the bank"))
    }

    @Test fun greekCallCommands() {
        assertEquals("Μαρία", said("Πάρε τη Μαρία"))
        assertEquals("Νίκο", said("Πάρε τον Νίκο τηλέφωνο"))
        assertEquals("Νίκο", said("Πάρε τηλέφωνο τον Νίκο"))
        assertEquals("Μαρία", said("Τηλεφώνησε στη Μαρία"))
        assertEquals("Γιώργο", said("Κάλεσε τον Γιώργο"))
        assertEquals("Nikos", said("Πάρε τον Nikos"))
        assertEquals("μαμά", said("πάρε τη μαμά"))
        assertEquals("Μαρία Ιωάννου", said("Κάνε μια κλήση στη Μαρία Ιωάννου"))
        assertTrue(Calling.parse("Πάρε τη Μαρία", now)!!.loose)
        assertFalse(Calling.parse("Πάρε τηλέφωνο τη Μαρία", now)!!.loose)
    }

    @Test fun numbers() {
        assertEquals("6944123456", Calling.parse("Call 6944 123 456", now)?.number)
        assertEquals("+306944123456", Calling.parse("Πάρε τηλέφωνο +30 6944 123456", now)?.number)
    }

    @Test fun notCallCommands() {
        listOf(
            "Call the bank on Friday", "Remind me to call mum in 20 minutes", "Call with Visa tomorrow at 3pm",
            "Team call every weekday at 9:30", "call me", "Call Maria tomorrow at 10", "What's next?",
            "Θύμισέ μου να πάρω τη μαμά σε 20 λεπτά", "Πάρε τη Μαρία αύριο στις 5", "Dentist tomorrow at 10am",
        ).forEach { assertNull(it, Calling.parse(it, now)) }
    }

    @Test fun callTargetOfReminderTitle() {
        assertEquals("Nikos", Calling.targetOfTitle("Call Nikos")?.name)
        assertEquals("Νίκο", Calling.targetOfTitle("Πάρε τον Νίκο τηλέφωνο")?.name)
        assertEquals("Μαρία", Calling.targetOfTitle("Τηλεφώνημα στη Μαρία")?.name)
        assertEquals("bank", Calling.targetOfTitle("Call the bank")?.name)
        assertEquals("Visa", Calling.targetOfTitle("Call with Visa")?.name)
        assertTrue(Calling.targetOfTitle("Call with Visa")!!.loose)
        assertNull(Calling.targetOfTitle("Team call"))
        assertNull(Calling.targetOfTitle("Dentist"))
    }

    @Test fun reminderTitlesFromVoiceGetACallTarget() {
        val en = VoiceParser.parse("Remind me to call Nikos at 5pm", now).draft
        assertNotNull(en.time)
        assertEquals("Nikos", Calling.targetOfTitle(en.title)?.name)
        val el = VoiceParser.parse("Θύμισέ μου να πάρω τον Νίκο στις 5 το απόγευμα", now).draft
        assertNotNull(el.time)
        val t = Calling.targetOfTitle(el.title)
        assertNotNull("title was ${el.title}", t)
        assertEquals("Νίκος Παπαδόπουλος", name(t!!.name!!))
    }
}
