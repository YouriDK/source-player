package com.source.player.data.freebox.auth

import com.source.player.data.freebox.FreeboxError
import com.source.player.data.freebox.isAuthError
import com.source.player.data.freebox.isTokenRejected
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PairingStatusTest {

    @Test fun nothingIsRejectedAtFirst() = assertFalse(PairingStatus().isRejected("old"))

    @Test fun aRejectedTokenStaysRejectedUntilANewOneIsGranted() {
        val status = PairingStatus()
        status.markRejected("old")
        assertTrue(status.isRejected("old"))
        assertFalse(status.isRejected("new"))
        status.clear()
        assertFalse(status.isRejected("old"))
    }

    @Test fun onlyInvalidTokenCountsAsRejected() {
        assertTrue(FreeboxError.Api("invalid_token").isTokenRejected())
        assertFalse(FreeboxError.Api("auth_required").isTokenRejected())
        assertFalse(FreeboxError.Http(403).isTokenRejected())
        assertFalse(FreeboxError.NotPaired.isTokenRejected())
    }

    @Test fun notPairedIsNotRetriedAsAnAuthError() = assertFalse(FreeboxError.NotPaired.isAuthError())
}
