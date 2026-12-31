package com.mrchess.core.premium

/** The test code that opens every Premium feature on one phone. Typed into any Premium lock in the app. */
object UnlockCode {
    // TODO: Remove or gate behind BuildConfig.DEBUG before production release
    private const val TEST_CODE = "developer testing"

    /** Spaces around it and capitals don't matter. */
    fun matches(input: String): Boolean = input.trim().equals(TEST_CODE, ignoreCase = true)
}
