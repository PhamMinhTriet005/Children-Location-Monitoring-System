package com.example.clms.domain.validation

import org.junit.Assert.assertEquals
import org.junit.Test

class ActivityClassifierTest {

    @Test
    fun `classifies speeds and accelerometer motion accurately`() {
        assertEquals("STILL", ActivityClassifier.classify(speedMps = 0.1f, linearAcceleration = 0.2f))
        assertEquals("MOVING", ActivityClassifier.classify(speedMps = 0.1f, linearAcceleration = 2.0f))
        assertEquals("WALKING", ActivityClassifier.classify(speedMps = 1.4f, linearAcceleration = 0.3f))
        assertEquals("RUNNING", ActivityClassifier.classify(speedMps = 3.5f, linearAcceleration = 0.5f))
    }

    @Test
    fun `computes near zero linear acceleration when stationary at earth gravity`() {
        val linear = ActivityClassifier.computeLinearAcceleration(0f, 0f, 9.80665f)
        assertEquals(0f, linear, 0.01f)
    }
}
