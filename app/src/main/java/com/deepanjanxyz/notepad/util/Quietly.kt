package com.deepanjanxyz.notepad.util

/** Runs [block] and drops any exception. */
internal inline fun ignoringFailure(block: () -> Unit) {
    try {
        block()
    } catch (_: Exception) {
    }
}
