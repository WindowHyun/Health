package com.windowhyun.health.data.tracking

import com.google.common.truth.Truth.assertThat
import com.windowhyun.health.core.util.haversineMeters
import com.windowhyun.health.domain.model.LocationSample
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * GPS 정확도 개선 검증: 칼만 필터 · 튄 값 · 오래된 값 · 첫 위치.
 *
 * 북쪽으로 일정한 속도로 달리는 가상의 러너에 오차를 섞어서, 실제 이동 거리와 얼마나 가까운지 잰다.
 */
class GpsAccuracyTest {

    private val baseLat = 37.5665
    private val baseLon = 126.9780
    private val metersPerDegreeLat = 111_195.0
    private val metersPerDegreeLon = metersPerDegreeLat * cos(Math.toRadians(baseLat))

    private fun fix(
        northMeters: Double,
        eastMeters: Double = 0.0,
        second: Long,
        accuracy: Float? = 5f,
        speed: Float? = null,
        speedAccuracy: Float? = null,
    ) = LocationSample(
        latitude = baseLat + northMeters / metersPerDegreeLat,
        longitude = baseLon + eastMeters / metersPerDegreeLon,
        accuracyMeters = accuracy,
        timestamp = second * 1000,
        speedMps = speed,
        speedAccuracyMps = speedAccuracy,
    )

    /** 3m/s 로 [seconds] 초 달린다. 위치마다 반경 [noise] m 안의 무작위 오차를 더한다. */
    private fun RunMetricsAccumulator.runNoisy(seconds: Int, noise: Double, seed: Int): Double {
        val random = Random(seed)
        var truth = 0.0
        for (t in 0..seconds) {
            val angle = random.nextDouble(0.0, 2 * Math.PI)
            val radius = random.nextDouble(0.0, noise)
            onLocation(
                fix(
                    northMeters = truth + radius * cos(angle),
                    eastMeters = radius * sin(angle),
                    second = t.toLong(),
                    accuracy = noise.toFloat(),
                    speed = 3f,
                    speedAccuracy = 0.5f,
                ),
            )
            advanceTime()
            truth += 3.0
        }
        return seconds * 3.0
    }

    @Test
    fun `smoothing keeps jittery gps from inflating the distance`() {
        val raw = RunMetricsAccumulator(smoothing = false)
        val smooth = RunMetricsAccumulator(smoothing = true)
        val truth = raw.runNoisy(seconds = 300, noise = 6.0, seed = 7)
        smooth.runNoisy(seconds = 300, noise = 6.0, seed = 7)

        val rawError = raw.distanceMeters - truth
        val smoothError = smooth.distanceMeters - truth

        // 필터가 없으면 지그재그가 거리를 크게 부풀리고, 있으면 실제에 훨씬 가깝다.
        assertThat(rawError).isGreaterThan(truth * 0.10)
        assertThat(Math.abs(smoothError)).isLessThan(truth * 0.06)
        assertThat(Math.abs(smoothError)).isLessThan(Math.abs(rawError) / 4)
    }

    @Test
    fun `smoothing does not lag a clean fast run`() {
        val smooth = RunMetricsAccumulator(smoothing = true)
        val truth = smooth.runNoisy(seconds = 600, noise = 1.0, seed = 3)

        // 깨끗한 신호에서는 필터가 거리를 깎아 먹지 않는다(뒤처짐으로 인한 손실은 1% 안).
        assertThat(smooth.distanceMeters).isWithin(truth * 0.01).of(truth)
    }

    /** 같은 자리에서 ±6m 로 흔들리는 신호를 [seconds] 초 넣고 쌓인 거리를 돌려준다. */
    private fun standingStill(smoothing: Boolean, seconds: Int, speed: Float? = null): Double {
        val acc = RunMetricsAccumulator(smoothing = smoothing)
        val random = Random(11)
        for (t in 0..seconds) {
            acc.onLocation(
                fix(
                    northMeters = random.nextDouble(-6.0, 6.0),
                    eastMeters = random.nextDouble(-6.0, 6.0),
                    second = t.toLong(),
                    accuracy = 6f,
                    speed = speed,
                    speedAccuracy = speed?.let { 0.3f },
                ),
            )
            acc.advanceTime()
        }
        return acc.distanceMeters
    }

    @Test
    fun `standing still with jitter adds far less distance when smoothed`() {
        val raw = standingStill(smoothing = false, seconds = 120)
        val smooth = standingStill(smoothing = true, seconds = 120)
        // 2분 동안 서 있었는데 날것으로는 수백 미터가 쌓인다. 필터를 거치면 그 일부만 남는다.
        assertThat(raw).isGreaterThan(300.0)
        assertThat(smooth).isLessThan(raw / 5)
    }

    @Test
    fun `a device that reports it is stopped adds no distance at all`() {
        assertThat(standingStill(smoothing = true, seconds = 120, speed = 0f)).isLessThan(5.0)
        assertThat(standingStill(smoothing = false, seconds = 120, speed = 0f)).isLessThan(5.0)
    }

    @Test
    fun `route points are the smoothed coordinates`() {
        val smooth = RunMetricsAccumulator(smoothing = true)
        smooth.onLocation(fix(0.0, second = 0))
        smooth.onLocation(fix(10.0, eastMeters = 9.0, second = 3, accuracy = 20f))

        val last = smooth.routePoints.last()
        val rawLat = baseLat + 10.0 / metersPerDegreeLat
        // 정확도가 나쁜 두 번째 점은 첫 점 쪽으로 끌려와, 날것의 좌표보다 남쪽에 찍힌다.
        assertThat(last.latitude).isLessThan(rawLat)
    }

    @Test
    fun `speed that disagrees with a position jump rejects the spike`() {
        val acc = RunMetricsAccumulator(smoothing = false)
        acc.onLocation(fix(0.0, second = 0, speed = 3f, speedAccuracy = 0.5f))
        acc.onLocation(fix(3.0, second = 1, speed = 3f, speedAccuracy = 0.5f))
        val before = acc.distanceMeters

        // 1초 만에 60m 를 튀었는데 기기가 잰 속도는 3m/s. 반사 신호가 만든 튄 값이다.
        acc.onLocation(fix(63.0, second = 2, accuracy = 8f, speed = 3f, speedAccuracy = 0.5f))
        assertThat(acc.distanceMeters).isEqualTo(before)

        // 이어지는 정상 값은 그대로 받는다.
        acc.onLocation(fix(9.0, second = 3, speed = 3f, speedAccuracy = 0.5f))
        assertThat(acc.distanceMeters).isGreaterThan(before)
    }

    @Test
    fun `an untrustworthy speed does not reject a real move`() {
        val acc = RunMetricsAccumulator(smoothing = false)
        acc.onLocation(fix(0.0, second = 0))
        // 속도 오차가 크면(10m/s) 그 속도를 믿지 않는다.
        acc.onLocation(fix(10.0, second = 2, speed = 0f, speedAccuracy = 10f))
        assertThat(acc.distanceMeters).isWithin(0.5).of(10.0)
    }

    @Test
    fun `stale or out of order samples are ignored`() {
        val acc = RunMetricsAccumulator(smoothing = false)
        acc.onLocation(fix(0.0, second = 10))
        acc.onLocation(fix(20.0, second = 14))
        val before = acc.distanceMeters
        val points = acc.routePoints.size

        // 더 오래된 시각, 같은 시각의 중복 전달.
        acc.onLocation(fix(40.0, second = 12))
        acc.onLocation(fix(40.0, second = 14))

        assertThat(acc.distanceMeters).isEqualTo(before)
        assertThat(acc.routePoints).hasSize(points)
    }

    @Test
    fun `first fix must be accurate before recording starts`() {
        val acc = RunMetricsAccumulator(smoothing = false)
        // 위성을 막 잡은 25m 짜리 위치로는 시작하지 않는다.
        acc.onLocation(fix(0.0, second = 0, accuracy = 25f))
        assertThat(acc.routePoints).isEmpty()

        acc.onLocation(fix(1.0, second = 1, accuracy = 12f))
        assertThat(acc.routePoints).hasSize(1)

        // 시작한 뒤에는 기존 기준(30m)까지 받는다.
        acc.onLocation(fix(20.0, second = 5, accuracy = 25f))
        assertThat(acc.routePoints).hasSize(2)
    }

    @Test
    fun `a persistently poor signal does not block recording forever`() {
        val acc = RunMetricsAccumulator(smoothing = false)
        // 도심처럼 계속 25m 짜리만 오는 곳. 처음 몇 개만 기다리고 그다음부터는 쌓는다.
        repeat(RunMetricsAccumulator.FIRST_FIX_PATIENCE) { i ->
            acc.onLocation(fix(i * 5.0, second = i.toLong(), accuracy = 25f))
        }
        assertThat(acc.routePoints).isEmpty()

        acc.onLocation(fix(20.0, second = 4, accuracy = 25f))
        assertThat(acc.routePoints).hasSize(1)
    }

    @Test
    fun `break segment forgets the filter state`() {
        val acc = RunMetricsAccumulator(smoothing = true)
        acc.onLocation(fix(0.0, second = 0))
        acc.onLocation(fix(10.0, second = 3))
        acc.breakSegment()

        // 멈춘 사이 멀리 옮겨 갔다가 이어 달린다. 필터가 옛 위치로 끌고 가면 안 된다.
        acc.onLocation(fix(5_000.0, second = 600))
        val resumed = acc.routePoints.last()
        assertThat(resumed.isSegmentStart).isTrue()
        val expected = baseLat + 5_000.0 / metersPerDegreeLat
        assertThat(haversineMeters(resumed.latitude, resumed.longitude, expected, baseLon)).isLessThan(0.5)
    }
}
