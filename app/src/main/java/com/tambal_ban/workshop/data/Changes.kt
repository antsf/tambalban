package com.tambal_ban.workshop.data

import com.tambal_ban.core.utils.GeoUtils
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Everything the suggestion form must send back: a field left out means "empty it" on the server. */
@Serializable
data class WorkshopFields(
    val name: String,
    val lat: Double,
    val lon: Double,
    val address: String? = null,
    val phone: String? = null,
    val whatsapp: String? = null,
    @SerialName("opening_hours") val openingHours: String? = null,
    @SerialName("motorcycle_tyres") val motorcycleTyres: Boolean = false,
    @SerialName("car_tyres") val carTyres: Boolean = false,
    @SerialName("truck_tyres") val truckTyres: Boolean = false,
    @SerialName("tubeless_repair") val tubelessRepair: Boolean = false,
    val vulcanizer: Boolean = false,
    val balancing: Boolean = false,
    val spooring: Boolean = false,
    @SerialName("roadside_service") val roadsideService: Boolean = false,
) {
    fun services(): Set<String> = listOfNotNull(
        "motorcycle_tyres".takeIf { motorcycleTyres }, "car_tyres".takeIf { carTyres },
        "truck_tyres".takeIf { truckTyres }, "tubeless_repair".takeIf { tubelessRepair },
        "vulcanizer".takeIf { vulcanizer }, "balancing".takeIf { balancing },
        "spooring".takeIf { spooring }, "roadside_service".takeIf { roadsideService },
    ).toSet()
}

@Serializable
data class Twin(val id: String, val name: String, val lat: Double, val lon: Double, val meters: Double)

@Serializable
data class OwnChange(
    val id: String,
    val kind: String,
    @SerialName("workshop_id") val workshopId: String,
    val name: String,
    val status: String,
    @SerialName("decision_note") val decisionNote: String? = null,
    val note: String? = null,
    val payload: JsonObject = JsonObject(emptyMap()),
)

/** Request bodies for POST /api/v2/workshops/{id}/changes. */
object ChangeBodies {
    val SERVICES = listOf(
        "motorcycle_tyres", "car_tyres", "truck_tyres", "tubeless_repair",
        "vulcanizer", "balancing", "spooring", "roadside_service",
    )

    private fun digits(value: String?) = value.orEmpty().filter { it.isDigit() }
        .replaceFirst(Regex("^0"), "62").replaceFirst(Regex("^8"), "628")

    fun sameNumber(a: String?, b: String?) = digits(a).isNotEmpty() && digits(a) == digits(b)

    fun data(
        name: String, address: String, phone: String, isWhatsapp: Boolean, openingHours: String,
        services: Set<String>, imageUrl: String?, note: String,
    ) = buildJsonObject {
        put("name", name.trim())
        put("address", address.trim())
        put("phone", phone.trim())
        put("phone_is_whatsapp", isWhatsapp)
        put("opening_hours", openingHours.trim())
        SERVICES.forEach { put(it, it in services) }
        if (!imageUrl.isNullOrBlank()) put("image_url", imageUrl)
        put("note", note.trim())
    }

    fun location(lat: Double, lon: Double, note: String) = buildJsonObject {
        put("kind", "location"); put("lat", lat); put("lon", lon); put("note", note.trim())
    }

    fun closed(state: String, note: String) = buildJsonObject {
        put("kind", "closed"); put("state", state); put("note", note.trim())
    }

    fun duplicate(otherId: String, note: String) = buildJsonObject {
        put("kind", "duplicate"); put("other_id", otherId); put("note", note.trim())
    }

    fun movedMeters(fromLat: Double, fromLon: Double, toLat: Double, toLon: Double): Int =
        Math.round(GeoUtils.calculateDistance(fromLat, fromLon, toLat, toLon) * 1000).toInt()
}
