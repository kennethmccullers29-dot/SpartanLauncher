package com.ken1dot.spartanlauncher

/** W10M People tile photo counts: 1 small, 9 medium, 15 wide, and 20 large. */
internal fun peopleCircleGrid(widthDp: Float, heightDp: Float): Pair<Int, Int> = when {
    widthDp < 90f && heightDp < 90f -> 1 to 1
    widthDp > heightDp * 1.4f -> 5 to 3
    widthDp > 160f && heightDp > 160f -> 5 to 4
    else -> 3 to 3
}
