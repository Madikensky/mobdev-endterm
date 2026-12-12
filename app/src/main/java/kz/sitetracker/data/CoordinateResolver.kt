package kz.sitetracker.data

import kz.sitetracker.data.remote.GeocodingApi
import java.util.concurrent.ConcurrentHashMap

data class Coordinates(val latitude: Double, val longitude: Double)

/** Finds where a city is. Returns null when the city is unknown; network problems are thrown to the caller. */
fun interface CoordinateResolver {
    suspend fun resolve(city: String): Coordinates?
}

class OpenMeteoCoordinateResolver(private val api: GeocodingApi) : CoordinateResolver {

    private val found = ConcurrentHashMap<String, Coordinates>()

    override suspend fun resolve(city: String): Coordinates? {
        val key = city.trim().lowercase()
        if (key.isEmpty()) return null
        found[key]?.let { return it }
        val hit = api.search(name = city.trim()).results.firstOrNull() ?: return null
        return Coordinates(hit.latitude, hit.longitude).also { found[key] = it }
    }
}
