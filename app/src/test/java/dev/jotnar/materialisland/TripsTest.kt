package dev.jotnar.materialisland

import dev.jotnar.materialisland.core.Trips
import dev.jotnar.materialisland.model.TripInfo
import org.junit.Assert.assertEquals
import org.junit.Test

class TripsTest {
    private val uber = "com.ubercab"
    private val eats = "com.ubercab.eats"
    private val amazon = "com.amazon.mShop.android.shopping"

    private fun stage(pkg: String, title: String) = Trips.parse(pkg, title, null, null).stage

    @Test fun rideReadsDriverPlateVehicleAndEta() {
        val t = Trips.parse(uber, "Carlos is on the way", "Gray Toyota Corolla · KLM-482 · 4 min", null)
        assertEquals(TripInfo.Type.RIDE, t.type)
        assertEquals("Carlos", t.driver)
        assertEquals("KLM-482", t.plate)
        assertEquals("Gray Toyota Corolla", t.vehicle)
        assertEquals("4 min", t.eta)
        assertEquals(1, t.stage)
    }

    @Test fun rideStages() {
        assertEquals(1, stage(uber, "Your driver has arrived"))
        assertEquals(2, stage(uber, "Heading to your destination"))
        // Lyft y Uber, ya en el coche, dicen la hora de llegada.
        assertEquals(2, stage(uber, "Arriving at 7:42 PM"))
        assertEquals(1, stage(uber, "Pickup arriving at 7:42 PM"))
        assertEquals(3, stage(uber, "You have arrived"))
    }

    @Test fun foodAndPackageStages() {
        assertEquals(1, stage(eats, "Preparing your order"))
        assertEquals(2, stage(eats, "Tu pedido va en camino"))
        assertEquals(3, stage(eats, "Your order has been delivered"))
        assertEquals(2, stage(amazon, "Saiu para entrega"))
        assertEquals(TripInfo.Type.PACKAGE, Trips.parse(amazon, "Shipped", null, null).type)
    }

    @Test fun stageNeverGoesBackUntilTheNotificationIsRemoved() {
        fun parse(title: String) = Trips.parse(uber, title, null, null, key = "trip", now = 1000).stage
        assertEquals(2, parse("Heading to your destination"))
        assertEquals(2, parse("Carlos is arriving"))
        Trips.forget("trip")
        assertEquals(1, parse("Carlos is arriving"))
    }

    @Test fun finishedOrOldTripStartsOver() {
        fun parse(title: String, now: Long) = Trips.parse(uber, title, null, null, key = "reused", now = now).stage
        assertEquals(3, parse("You have arrived", 0))
        assertEquals(1, parse("Carlos is arriving", 1000))
        assertEquals(2, parse("Heading to your destination", 2000))
        assertEquals(1, parse("Carlos is arriving", 4 * 60 * 60 * 1000L))
        Trips.forget("reused")
    }
}
