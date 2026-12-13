package com.windowhyun.health.data.tracking

import com.google.common.truth.Truth.assertThat
import com.windowhyun.health.core.util.haversineMeters
import com.windowhyun.health.domain.model.LocationSample
import org.junit.Test
import kotlin.random.Random

class GpsSmootherTest {

    private val baseLat = 37.5
    private val baseLon = 127.0
    private val metersPerDegreeLat = 111_195.0

    private fun sample(
        northMeters: Double,
        second: Long,
        accuracy: Float? = 5f,
        speed: Float? = null,
        speedAccuracy: Float? = null,
    ) = LocationSample(
        latitude = baseLat + northMeters / metersPerDegreeLat,
        longitude = baseLon,
        accuracyMeters = accuracy,
        timestamp = second * 1000,
        speedMps = speed,
        speedAccuracyMps = speedAccuracy,
    )

    private fun metersNorth(lat: Double) = (lat - baseLat) * metersPerDegreeLat

    @Test
    fun `first sample passes through unchanged`() {
        val smoother = GpsSmoother()
        val input = sample(0.0, 0)
        assertThat(smoother.smooth(input)).isEqualTo(input)
        assertThat(smoother.hasFix).isTrue()
    }

    @Test
    fun `an inaccurate sample moves the estimate less than an accurate one`() {
        val accurate = GpsSmoother().also { it.smooth(sample(0.0, 0)) }
        val vague = GpsSmoother().also { it.smooth(sample(0.0, 0)) }

        val a = accurate.smooth(sample(20.0, 1, accuracy = 2f))
        val v = vague.smooth(sample(20.0, 1, accuracy = 30f))

        assertThat(metersNorth(a.latitude)).isGreaterThan(metersNorth(v.latitude) * 2)
    }

    @Test
    fun `a steady run is tracked without lag`() {
        val smoother = GpsSmoother()
        var last = sample(0.0, 0)
        for (t in 0..60) last = smoother.smooth(sample(3.0 * t, t.toLong(), accuracy = 5f))

        // 일정한 속도로 달리면 다듬은 위치가 실제 위치와 같다(위치만 보는 필터는 몇 미터 뒤처진다).
        assertThat(metersNorth(last.latitude)).isWithin(0.5).of(180.0)
    }

    @Test
    fun `jitter around a fixed spot is flattened`() {
        val smoother = GpsSmoother()
        val random = Random(5)
        val raw = mutableListOf<Double>()
        val smoothed = mutableListOf<Double>()
        for (t in 0..120) {
            val measured = random.nextDouble(-6.0, 6.0)
            val out = smoother.smooth(sample(measured, t.toLong(), accuracy = 6f))
            if (t > 20) {
                raw += measured
                smoothed += metersNorth(out.latitude)
            }
        }
        fun rms(values: List<Double>) = Math.sqrt(values.sumOf { it * it } / values.size)
        // 측정값은 ±6m 로 흔들린다. 다듬은 위치가 흔들리는 정도(제곱평균)는 그보다 확실히 작다.
        assertThat(rms(smoothed)).isLessThan(rms(raw) * 0.7)
    }

    @Test
    fun `a device reporting a stop pins the estimate`() {
        val smoother = GpsSmoother()
        for (t in 0..20) smoother.smooth(sample(3.0 * t, t.toLong(), speed = 3f, speedAccuracy = 0.3f))
        // 달리다가 멈췄다. 기기는 속도 0 을 알려 주지만 위치는 계속 5m 안에서 흔들린다.
        val random = Random(9)
        val outputs = (21..60).map { t ->
            smoother.smooth(
                sample(60.0 + random.nextDouble(-5.0, 5.0), t.toLong(), accuracy = 6f, speed = 0f, speedAccuracy = 0.3f),
            )
        }
        val spread = outputs.takeLast(20).map { metersNorth(it.latitude) }
        assertThat(spread.max() - spread.min()).isLessThan(2.0)
    }

    @Test
    fun `reset starts a fresh estimate`() {
        val smoother = GpsSmoother()
        smoother.smooth(sample(0.0, 0))
        smoother.reset()
        assertThat(smoother.hasFix).isFalse()

        val far = sample(5_000.0, 100)
        assertThat(smoother.smooth(far)).isEqualTo(far)
    }

    @Test
    fun `missing accuracy is treated as a moderate error not a perfect fix`() {
        val smoother = GpsSmoother().also { it.smooth(sample(0.0, 0, accuracy = 3f)) }
        val out = smoother.smooth(sample(20.0, 1, accuracy = null))
        // 정확도를 모르면 새 값을 그대로 믿지 않는다.
        assertThat(metersNorth(out.latitude)).isLessThan(20.0)
        assertThat(metersNorth(out.latitude)).isGreaterThan(0.0)
    }

    @Test
    fun `smoothed distance of a straight run matches the truth`() {
        val smoother = GpsSmoother()
        var previous: LocationSample? = null
        var distance = 0.0
        val random = Random(2)
        for (t in 0..300) {
            val out = smoother.smooth(sample(3.0 * t + random.nextDouble(-4.0, 4.0), t.toLong(), accuracy = 5f))
            previous?.let { distance += haversineMeters(it.latitude, it.longitude, out.latitude, out.longitude) }
            previous = out
        }
        assertThat(distance).isWithin(900.0 * 0.03).of(900.0)
    }
}
