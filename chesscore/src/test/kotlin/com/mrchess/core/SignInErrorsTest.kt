package com.mrchess.core

import com.mrchess.core.sync.SignInErrors
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SignInErrorsTest {
    @Test fun googlesOwnCancellationIsAConfigErrorNotAUserCancel() {
        // What Credential Manager reports when com.mrchess.app's SHA-1 is not in Firebase.
        assertFalse(SignInErrors.isUserCancel("[16] Account reauth failed.", 3_000))
        assertFalse(SignInErrors.isUserCancel("activity is cancelled by the user.", 120)) // closed before anyone could tap
    }

    @Test fun aPersonClosingTheSheetIsAUserCancel() {
        assertTrue(SignInErrors.isUserCancel("activity is cancelled by the user.", 2_500))
        assertTrue(SignInErrors.isUserCancel(null, 1_200))
    }
}
