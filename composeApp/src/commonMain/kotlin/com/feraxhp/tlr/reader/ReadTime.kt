package com.feraxhp.tlr.reader

data class ReadTime(
    val year: Int,
    val month: Int,
    val day: Int,
    val hour: Int,
    val minute: Int,
    val second: Int
) {
    override fun toString(): String {
        return "$year-$month-$day $hour:$minute:$second"
    }
}
