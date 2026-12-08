package com.tempo.planner.core

// =====================================================================
// Settings menu: a short list of groups, each opening its own page
// =====================================================================

/**
 * The pages of Settings. [MENU] is the list of groups; [PHONE] is the phone-setup checklist,
 * reached from the status line at the top of the menu. Every other page is one group of the menu.
 */
enum class SettingsPage(val title: String, val titleEl: String, val sub: String = "", val subEl: String = "") {
    MENU("Settings", "Ρυθμίσεις"),
    VOICE("Voice & language", "Φωνή & γλώσσα", "Languages, voices, talk back, commands", "Γλώσσες, φωνές, απαντήσεις, εντολές"),
    HOME("Home screen", "Αρχική οθόνη", "Tiles, order, animation, layout", "Πλακίδια, σειρά, κίνηση, διάταξη"),
    REMINDERS("Reminders & sounds", "Υπενθυμίσεις & ήχοι", "Default reminder, never late, sounds", "Προεπιλεγμένη υπενθύμιση, ποτέ αργά, ήχοι"),
    DAY("Morning & evening", "Πρωί & βράδυ", "Briefing, news, weather, end-of-day wrap", "Ενημέρωση, ειδήσεις, καιρός, κλείσιμο ημέρας"),
    MODES("Modes & places", "Λειτουργίες & μέρη", "Quiet, car, places, birthdays", "Αθόρυβη, αυτοκίνητο, μέρη, γενέθλια"),
    PRIVACY("Privacy & backup", "Απόρρητο & αντίγραφα", "Lock, hidden details, backup, restore", "Κλείδωμα, κρυφές λεπτομέρειες, αντίγραφα, επαναφορά"),
    PHONE("Phone setup", "Ρύθμιση τηλεφώνου"),
    ;

    fun title(greek: Boolean) = if (greek) titleEl else title
    fun sub(greek: Boolean) = if (greek) subEl else sub

    companion object {
        /** The groups listed on the menu, in this order. */
        val GROUPS: List<SettingsPage> = listOf(VOICE, HOME, REMINDERS, DAY, MODES, PRIVACY)
    }
}

object SettingsMenu {
    /** Where Back goes from [page]: a group returns to the menu; the menu leaves Settings (null). */
    fun back(page: SettingsPage): SettingsPage? = if (page == SettingsPage.MENU) null else SettingsPage.MENU

    /**
     * The phone-setup line at the top of the menu: all green gives one short line,
     * anything to fix says how many, so it is never hidden behind a tap.
     */
    fun phoneLine(problems: Int, greek: Boolean): String = when {
        problems <= 0 -> if (greek) "Το τηλέφωνο είναι έτοιμο" else "Phone is set up"
        problems == 1 -> if (greek) "1 ρύθμιση τηλεφώνου θέλει προσοχή" else "1 phone setting needs attention"
        else -> if (greek) "$problems ρυθμίσεις τηλεφώνου θέλουν προσοχή" else "$problems phone settings need attention"
    }

    fun phoneSub(problems: Int, greek: Boolean): String =
        if (problems <= 0) (if (greek) "Οι υπενθυμίσεις θα έρχονται στην ώρα τους" else "Reminders will arrive on time")
        else (if (greek) "Πατήστε για διόρθωση" else "Tap to fix")
}
