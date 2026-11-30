package com.runtrack.ui

import org.junit.Assert.*
import org.junit.Test

class RunningRouteTest {
    private fun point(latitude: Double, time: Long, accuracy: Float = 5f) =
        RoutePoint(latitude, 127.0, time, accuracy)

    @Test fun distanceAndPaceUseElapsedTimeDividedByDistance() {
        val route = RunningRoute()
        route.start("one")
        route.add(point(37.0, 0))
        route.add(point(37.001, 20_000))
        assertEquals(111.2, route.state.value.distanceMeters, 0.2)
        assertEquals(5.0, runningPace(600, 2000.0)!!, 0.0001)
        assertNull(runningPace(600, 0.0))
        assertNull(runningPace(0, 2000.0))
    }

    @Test fun filtersNoisePoorAccuracyAndImpossibleJumpsWithoutInflatingDistance() {
        val route = RunningRoute()
        route.start("one")
        route.add(point(37.0, 0))
        route.add(point(37.00001, 2_000))
        route.add(point(37.001, 4_000, 50f))
        assertEquals(0.0, route.state.value.distanceMeters, 0.0)
        route.add(point(37.1, 6_000))
        assertTrue(route.state.value.hasGaps)
        route.add(point(37.0001, 8_000))
        assertEquals(0.0, route.state.value.distanceMeters, 0.0)
        assertEquals(2, route.state.value.segments.size)
    }

    @Test fun gapsDoNotConnectDistantPointsAndNewSessionsReset() {
        val route = RunningRoute()
        route.start("one")
        route.add(point(37.0, 0))
        route.add(point(37.0001, 5_000))
        val before = route.state.value.distanceMeters
        route.add(point(37.01, 40_000))
        assertEquals(before, route.state.value.distanceMeters, 0.0)
        assertTrue(route.state.value.hasGaps)
        assertEquals(2, route.state.value.segments.size)
        route.start("one")
        assertEquals(before, route.state.value.distanceMeters, 0.0)
        route.start("two")
        assertEquals(RouteSnapshot(), route.state.value)
        route.clear()
        route.add(point(37.0, 0))
        assertEquals(RouteSnapshot(), route.state.value)
    }
}
