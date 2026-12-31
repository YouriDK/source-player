package com.source.player.service

import java.net.ConnectException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class)
class SonosReachTest {

    @Test fun speakerThatRefusesTheConnectionIsReportedNotThrown() = runBlocking {
        assertFalse(reachesSpeaker { throw ConnectException("Failed to connect to /192.168.1.120:1400") })
    }

    @Test fun speakerThatAnswersIsReached() = runBlocking { assertTrue(reachesSpeaker {}) }

    @Test fun cancellationIsNotAnUnreachableSpeaker() {
        assertThrows(CancellationException::class.java) {
            runBlocking { reachesSpeaker { throw CancellationException("gone") } }
        }
    }
}
