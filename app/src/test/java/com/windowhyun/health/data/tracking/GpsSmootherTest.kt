package com.windowhyun.health.data.tracking

import com.google.common.truth.Truth.assertThat
import com.windowhyun.health.core.util.haversineMeters
import com.windowhyun.health.domain.model.LocationSample
import org.junit.Test

class GpsSmootherTest {

    private fun sample(lat: Double, lon: Double, second: Long, accuracy: Float? = 5f, speed: Float? = null) =
        LocationSample(lat, lon, accuracyMeters = accuracy, timestamp = second * 1000, speedMps = speed)

    @Test
    fun `first sample passes through unchanged`() {
        val smoother = GpsSmoother()
        val input = sample(37.5, 127.0, 0)
        assertThat(smoother.smooth(input)).isEqualTo(input)
        assertThat(smoother.hasFix).isTrue()
    }

    @Test
    fun `an inaccurate sample moves the estimate less than an accurate one`() {
        val accurate = GpsSmoother().also { it.smooth(sample(37.5, 127.0, 0)) }
        val vague = GpsSmoother().also { it.smooth(sample(37.5, 127.0, 0)) }

        val target = 37.5 + 0.0002 // 약 22m 북쪽
        val a = accurate.smooth(sample(target, 127.0, 1, accuracy = 2f))
        val v = vague.smooth(sample(target, 127.0, 1, accuracy = 30f))

        val fromA = haversineMeters(37.5, 127.0, a.latitude, a.longitude)
        val fromV = haversineMeters(37.5, 127.0, v.latitude, v.longitude)
        assertThat(fromA).isGreaterThan(fromV)
        assertThat(fromV).isLessThan(fromA / 2)
    }

    @Test
    fun `a known fast speed makes the filter follow faster`() {
        val slow = GpsSmoother().also { it.smooth(sample(37.5, 127.0, 0)) }
        val fast = GpsSmoother().also { it.smooth(sample(37.5, 127.0, 0)) }

        val target = 37.5 + 0.0001
        val s = slow.smooth(sample(target, 127.0, 1, accuracy = 8f, speed = 0f))
        val f = fast.smooth(sample(target, 127.0, 1, accuracy = 8f, speed = 9f))

        assertThat(f.latitude).isGreaterThan(s.latitude)
    }

    @Test
    fun `reset starts a fresh estimate`() {
        val smoother = GpsSmoother()
        smoother.smooth(sample(37.5, 127.0, 0))
        smoother.reset()
        assertThat(smoother.hasFix).isFalse()

        val far = sample(38.0, 128.0, 100)
        assertThat(smoother.smooth(far)).isEqualTo(far)
    }

    @Test
    fun `missing accuracy is treated as a moderate error not a perfect fix`() {
        val smoother = GpsSmoother().also { it.smooth(sample(37.5, 127.0, 0, accuracy = 3f)) }
        val out = smoother.smooth(sample(37.5002, 127.0, 1, accuracy = null))
        // 정확도를 모르면 새 값을 그대로 믿지 않는다.
        assertThat(out.latitude).isLessThan(37.5002)
        assertThat(out.latitude).isGreaterThan(37.5)
    }
}
