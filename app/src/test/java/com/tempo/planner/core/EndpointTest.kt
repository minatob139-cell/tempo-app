package com.tempo.planner.core

import com.tempo.planner.core.Endpoint.Action
import org.junit.Assert.assertEquals
import org.junit.Test

class EndpointTest {
    private val start = 1_000_000L

    @Test fun keepsListeningWhileNothingWasSaidYet() {
        assertEquals(Action.NONE, Endpoint.next(start + 5_000, start, null, false, null))
    }

    @Test fun keepsListeningWhileWordsKeepComing() {
        assertEquals(Action.NONE, Endpoint.next(start + 6_000, start, start + 5_000, true, null))
    }

    @Test fun stopsAfterAQuietPauseFollowingWords() {
        val lastWords = start + 3_000
        assertEquals(Action.STOP_LISTENING, Endpoint.next(lastWords + Endpoint.QUIET_AFTER_WORDS_MS, start, lastWords, true, null))
    }

    @Test fun stopsAtTheTimeLimitEvenWithoutWords() {
        assertEquals(Action.STOP_LISTENING, Endpoint.next(start + Endpoint.MAX_LISTEN_MS, start, null, false, null))
    }

    @Test fun waitsBrieflyForTheFinalTextAfterStopping() {
        val stopped = start + 5_000
        assertEquals(Action.NONE, Endpoint.next(stopped + 1_000, start, start + 3_000, true, stopped))
    }

    @Test fun usesTheWordsOnScreenWhenTheFinalTextNeverArrives() {
        val stopped = start + 5_000
        assertEquals(Action.USE_LAST_TEXT, Endpoint.next(stopped + Endpoint.RESULT_WAIT_MS, start, start + 3_000, true, stopped))
    }

    @Test fun givesUpWhenNothingWasHeardAndNoFinalTextArrives() {
        val stopped = start + 5_000
        assertEquals(Action.GIVE_UP, Endpoint.next(stopped + Endpoint.RESULT_WAIT_MS, start, null, false, stopped))
    }

    @Test fun normalPauseIsLongerThanTheServiceOwnSilenceSetting() {
        // The speech service is asked to end after 1.8 s of silence; the app only steps in after that.
        assert(Endpoint.QUIET_AFTER_WORDS_MS > 1_800L)
    }
}
