package com.tambal_ban.workshop.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Body for POST /api/v2/workshops. What is left at its default is not sent: the server refuses null. */
@Serializable
data class WorkshopSubmission(
    val name: String,
    val lat: Double,
    val lon: Double,
    val address: String? = null,
    val city: String? = null,
    val province: String? = null,
    val phone: String? = null,
    val whatsapp: String? = null,
    @SerialName("opening_hours") val openingHours: String? = null,
    @SerialName("image_url") val imageUrl: String? = null,
    @SerialName("motorcycle_tyres") val motorcycleTyres: Boolean = false,
    @SerialName("car_tyres") val carTyres: Boolean = false,
    @SerialName("truck_tyres") val truckTyres: Boolean = false,
    @SerialName("tubeless_repair") val tubelessRepair: Boolean = false,
    val vulcanizer: Boolean = false,
    val balancing: Boolean = false,
    val spooring: Boolean = false,
    @SerialName("roadside_service") val roadsideService: Boolean = false,
)
