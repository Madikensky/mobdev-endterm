package kz.sitetracker.data

import org.junit.Assert.assertEquals
import org.junit.Test

class WorkSafetyTest {

    @Test
    fun calmClearWeatherIsSafe() =
        assertEquals(WorkSafety.SAFE, WorkSafety.evaluate(3.0, 12.0, WeatherKind.CLEAR))

    @Test
    fun strongGustsOrThunderstormAreUnsafe() {
        assertEquals(WorkSafety.UNSAFE, WorkSafety.evaluate(15.0, 12.0, WeatherKind.CLEAR))
        assertEquals(WorkSafety.UNSAFE, WorkSafety.evaluate(2.0, 20.0, WeatherKind.THUNDERSTORM))
    }

    @Test
    fun moderateGustsSnowAndExtremeTemperaturesNeedCaution() {
        assertEquals(WorkSafety.CAUTION, WorkSafety.evaluate(10.0, 5.0, WeatherKind.OVERCAST))
        assertEquals(WorkSafety.CAUTION, WorkSafety.evaluate(2.0, -5.0, WeatherKind.SNOW))
        assertEquals(WorkSafety.CAUTION, WorkSafety.evaluate(2.0, -25.0, WeatherKind.CLEAR))
        assertEquals(WorkSafety.CAUTION, WorkSafety.evaluate(2.0, 38.0, WeatherKind.CLEAR))
    }

    @Test
    fun wmoCodesAreGrouped() {
        assertEquals(WeatherKind.CLEAR, WeatherKind.fromCode(0))
        assertEquals(WeatherKind.SNOW, WeatherKind.fromCode(71))
        assertEquals(WeatherKind.THUNDERSTORM, WeatherKind.fromCode(95))
        assertEquals(WeatherKind.UNKNOWN, WeatherKind.fromCode(1234))
    }
}
