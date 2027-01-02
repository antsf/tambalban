package com.tambal_ban.workshop.ui

/**
 * How far the Tambah button must rise so that it covers no ad. [fabTop] and [fabBottom] are its resting
 * place, [ads] the top and bottom of each ad on screen, all in the same coordinates.
 */
fun fabLift(fabTop: Int, fabBottom: Int, ads: List<Pair<Int, Int>>, gap: Int): Int {
    var lift = 0
    // From the lowest ad up: rising above one can put the button on the next.
    for ((top, bottom) in ads.sortedByDescending { it.first }) {
        if (top < fabBottom - lift && bottom > fabTop - lift) lift = fabBottom - top + gap
    }
    return lift
}
