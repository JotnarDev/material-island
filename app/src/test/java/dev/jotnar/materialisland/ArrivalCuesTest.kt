package dev.jotnar.materialisland

import dev.jotnar.materialisland.core.ArrivalCues
import dev.jotnar.materialisland.core.Cue
import dev.jotnar.materialisland.model.IslandItem
import dev.jotnar.materialisland.model.Kind
import org.junit.Assert.assertEquals
import org.junit.Test

class ArrivalCuesTest {
    private val cues = ArrivalCues()
    private val call = IslandItem(id = "call", kind = Kind.CALL, title = "Mom", incoming = true)
    private val timer = IslandItem(id = "timer", kind = Kind.TIMER, title = "Timer")
    private val message = IslandItem(id = "msg", kind = Kind.NOTIFICATION, title = "Alex")

    private fun next(primary: IslandItem?, vararg behind: IslandItem) =
        cues.next(primary, (listOfNotNull(primary) + behind).map { it.id }.toSet())

    @Test fun eachTypeHasItsOwnCue() {
        assertEquals(Cue.CALL, next(call))
        assertEquals(Cue.TIMER, next(timer))
        assertEquals(Cue.MESSAGE, next(message))
        assertEquals(Cue.ARRIVE, next(IslandItem(id = "song", kind = Kind.MEDIA, title = "Song")))
        assertEquals(Cue.ARRIVE, next(call.copy(id = "outgoing", incoming = false)))
    }

    @Test fun comingBackToTheFrontIsNotANewArrival() {
        assertEquals(Cue.TIMER, next(timer))
        assertEquals(Cue.MESSAGE, next(message, timer))
        assertEquals(Cue.ARRIVE, next(timer))
    }

    @Test fun somethingThatLeftAndReturnsIsNewAgain() {
        assertEquals(Cue.MESSAGE, next(message))
        assertEquals(null, next(null))
        assertEquals(Cue.MESSAGE, next(message))
    }
}
