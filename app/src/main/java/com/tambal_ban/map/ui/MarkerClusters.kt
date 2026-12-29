package com.tambal_ban.map.ui

import com.tambal_ban.workshop.data.Workshop
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.sin

/**
 * Groups workshops whose markers would overlap on a Web Mercator world that is [worldPx] wide.
 * With [minGapPx] 0 nothing is grouped.
 * The selected workshop is never grouped and always comes first.
 */
// shortcut: compares every workshop with every group, fine for hundreds; use a grid for thousands.
fun clusterWorkshops(workshops: List<Workshop>, worldPx: Double, minGapPx: Int, selectedId: String?): List<List<Workshop>> {
    val (selected, others) = workshops.partition { it.id == selectedId }
    val groups = mutableListOf<Triple<Double, Double, MutableList<Workshop>>>()
    others.forEach { workshop ->
        val x = (workshop.lon + 180) / 360 * worldPx
        val sinLat = sin(Math.toRadians(workshop.lat))
        val y = (0.5 - ln((1 + sinLat) / (1 - sinLat)) / (4 * PI)) * worldPx
        val near = groups.firstOrNull { (gx, gy) -> hypot(gx - x, gy - y) < minGapPx }
        if (near != null) near.third += workshop else groups += Triple(x, y, mutableListOf(workshop))
    }
    return selected.map { listOf(it) } + groups.map { it.third }
}
