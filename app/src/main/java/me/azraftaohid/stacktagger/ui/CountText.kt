package me.azraftaohid.stacktagger.ui

/**
 * [count] with [noun] in the right number for English copy: `countOf(1, "photo")` is
 * `"1 photo"`, `countOf(2, "photo")` is `"2 photos"`. Every noun the app counts takes a plain `s`.
 */
fun countOf(count: Int, noun: String): String = if (count == 1) "1 $noun" else "$count ${noun}s"
