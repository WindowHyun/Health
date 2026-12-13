package com.windowhyun.health.data.tracking

import com.windowhyun.health.core.util.haversineMeters
import com.windowhyun.health.core.util.paceSecPerKm
import com.windowhyun.health.domain.model.LocationSample
import com.windowhyun.health.domain.model.RunLap
import com.windowhyun.health.domain.model.RunPoint

/**
 * GPS 샘플을 받아 거리 / 페이스 / Lap 을 누적하는 순수 계산기.
 *
 * android 타입에 의존하지 않으므로 JVM 단위 테스트로 전체 로직을 검증할 수 있다.
 * 시간은 바깥(서비스의 1초 타이머)에서 [advanceTime] 으로 넣어 준다.
 */
class RunMetricsAccumulator(
    private val autoLapMeters: Int = 1_000,
    /** GPS 떨림을 칼만 필터로 다듬는다. 거리와 경로 모두 다듬은 좌표를 쓴다. */
    smoothing: Boolean = true,
) {

    private val smoother: GpsSmoother? = if (smoothing) GpsSmoother() else null

    /** 직전에 받아들인 위치(다듬은 좌표). 거리와 이동 판단의 기준이다. */
    private var lastAccepted: LocationSample? = null
    private var segmentBreakPending = true

    /** 구간 첫 위치로 쓰기에 너무 부정확해서 건너뛴 샘플 수. 너무 오래 기다리지 않게 센다. */
    private var skippedFirstFixes = 0

    /** 현재 구간 페이스 계산용 (경과초, 누적거리) 표본. */
    private val paceWindow = ArrayDeque<Pair<Long, Double>>()

    var distanceMeters: Double = 0.0
        private set

    var elapsedSeconds: Long = 0
        private set

    var currentPaceSecPerKm: Double = 0.0
        private set

    var bestPaceSecPerKm: Double = 0.0
        private set

    val laps: List<RunLap> get() = _laps
    private val _laps = mutableListOf<RunLap>()

    /** 아직 DB 에 저장하지 않은 경로 포인트. 저장하면 비워진다. */
    private val pendingPoints = mutableListOf<RunPoint>()

    /** 화면에 지도를 그리기 위한 전체 경로. 저장 여부와 무관하게 계속 쌓인다. */
    private val _routePoints = mutableListOf<RunPoint>()
    val routePoints: List<RunPoint> get() = _routePoints

    private var lastLapDistance = 0.0
    private var lastLapElapsed = 0L

    /**
     * 걸음 센서가 주는 마지막 누적값.
     *
     * 센서는 부팅 이후 누적값을 주므로 직전 값과의 차이만 더한다.
     * 일시정지하면 null 로 비워서, 재개 후 첫 값은 기준점만 새로 잡고
     * 정지한 동안 걸은 수가 더해지지 않게 한다.
     */
    private var lastRawStepCount: Long? = null

    var steps: Long = 0
        private set

    val averagePaceSecPerKm: Double get() = paceSecPerKm(distanceMeters, elapsedSeconds)

    /** 평균 케이던스(분당 걸음 수). */
    val cadenceStepsPerMinute: Int
        get() = if (elapsedSeconds <= 0 || steps <= 0) {
            0
        } else {
            (steps * 60.0 / elapsedSeconds).toInt()
        }

    /** 평균 보폭(m). 걸음 수가 없으면 0. */
    val strideMeters: Double
        get() = if (steps <= 0) 0.0 else distanceMeters / steps

    /**
     * 일시정지 후 재개. 다음 위치는 새 구간의 시작으로 표시되고
     * 정지한 사이에 이동한 거리는 누적하지 않는다.
     */
    fun breakSegment() {
        lastAccepted = null
        skippedFirstFixes = 0
        smoother?.reset()
        segmentBreakPending = true
        paceWindow.clear()
        lastRawStepCount = null
    }

    /**
     * 걸음 센서 값 1건. [rawCumulative] 는 부팅 이후 누적값이다.
     *
     * 기기를 재부팅하면 누적값이 0 으로 돌아가는데, 그때는 값이 줄어드는 것으로
     * 보이므로 기준점만 새로 잡고 더하지 않는다.
     */
    fun onStepCount(rawCumulative: Long) {
        val last = lastRawStepCount
        if (last != null && rawCumulative >= last) {
            steps += rawCumulative - last
        }
        lastRawStepCount = rawCumulative
    }

    /** 1초 타이머가 호출한다. 일시정지 중에는 호출하지 않는다. */
    fun advanceTime(seconds: Long = 1) {
        elapsedSeconds += seconds
        updateCurrentPace()
    }

    /**
     * GPS 샘플 1건 처리.
     *
     * @return 이번 호출로 새로 만들어진 Lap 목록 (없으면 빈 목록)
     */
    fun onLocation(raw: LocationSample): List<RunLap> {
        if (!isUsable(raw)) return emptyList()

        // 필터는 쓸 만한 측정값으로만 갱신한다. 튄 값이 들어가면 그 뒤 몇 초의 위치가 끌려간다.
        val sample = smoother?.smooth(raw) ?: raw
        if (!isMovement(sample)) return emptyList()

        val previous = lastAccepted
        val isSegmentStart = segmentBreakPending
        if (previous != null) {
            distanceMeters += haversineMeters(
                previous.latitude,
                previous.longitude,
                sample.latitude,
                sample.longitude,
            )
        }
        lastAccepted = sample
        segmentBreakPending = false

        val point = RunPoint(
            latitude = sample.latitude,
            longitude = sample.longitude,
            altitude = sample.altitude,
            timestamp = sample.timestamp,
            isSegmentStart = isSegmentStart,
        )
        pendingPoints += point
        _routePoints += point

        paceWindow.addLast(elapsedSeconds to distanceMeters)
        trimPaceWindow()
        updateCurrentPace()

        return checkLaps()
    }

    /**
     * 측정값 자체가 믿을 만한가. 필터에 넣기 전에 걸러 낸다.
     * - 정확도가 나쁘거나 알 수 없는 샘플은 버린다. 첫 위치는 특히 나쁘므로 더 엄격하게 본다
     * - 직전보다 오래된 샘플(캐시된 위치, 순서가 뒤바뀐 전달)은 버린다
     * - 사람이 낼 수 없는 속도, 또는 기기가 잰 속도와 어긋나는 거리로 튀면 버린다
     */
    private fun isUsable(sample: LocationSample): Boolean {
        val accuracy = sample.accuracyMeters ?: return false
        if (accuracy > MAX_ACCURACY_METERS) return false
        val previous = lastAccepted
        if (previous == null) {
            // 위성을 막 잡은 첫 위치는 오차가 커서, 둘째 점과의 거리가 그대로 거리에 쌓인다.
            // 좋은 위치가 올 때까지 잠깐 기다리되, 신호가 계속 나쁜 곳(도심)에서는 기록을 포기하지 않는다.
            if (accuracy <= MAX_FIRST_FIX_ACCURACY_METERS || skippedFirstFixes >= FIRST_FIX_PATIENCE) return true
            skippedFirstFixes++
            return false
        }
        if (sample.timestamp <= previous.timestamp) return false

        val meters = haversineMeters(
            previous.latitude,
            previous.longitude,
            sample.latitude,
            sample.longitude,
        )
        val deltaSeconds = (sample.timestamp - previous.timestamp) / 1000.0
        if (meters / deltaSeconds > MAX_SPEED_MPS) return false

        // 기기가 도플러로 잰 속도는 좌표 차이보다 정확하다. 그 속도로 갈 수 있는 거리에 오차 반경을
        // 더한 것보다 훨씬 멀리 찍혔다면 건물에 반사된 신호가 만든 튄 값이다.
        val speed = sample.speedMps
        val speedError = sample.speedAccuracyMps
        if (speed != null && (speedError == null || speedError <= MAX_TRUSTED_SPEED_ERROR_MPS)) {
            val reachable = (speed + (speedError ?: 0f)) * deltaSeconds + SPIKE_ACCURACY_FACTOR * accuracy +
                SPIKE_SLACK_METERS
            if (meters > reachable) return false
        }
        return true
    }

    /** 다듬은 위치가 직전 위치에서 충분히 움직였는가(가만히 있을 때의 떨림은 거리에 넣지 않는다). */
    private fun isMovement(sample: LocationSample): Boolean {
        val previous = lastAccepted ?: return true
        // 기기가 도플러로 "멈췄다"고 알려 주면(믿을 만한 속도일 때) 좌표가 흔들려도 이동으로 세지 않는다.
        val speed = sample.speedMps
        val speedError = sample.speedAccuracyMps
        if (speed != null && speed <= GpsSmoother.STOPPED_SPEED_MPS &&
            (speedError == null || speedError <= MAX_TRUSTED_SPEED_ERROR_MPS)
        ) {
            return false
        }
        val meters = haversineMeters(
            previous.latitude,
            previous.longitude,
            sample.latitude,
            sample.longitude,
        )
        return meters >= MIN_DISPLACEMENT_METERS
    }

    /** 최근 [PACE_WINDOW_SECONDS] 초만 남긴다. */
    private fun trimPaceWindow() {
        while (paceWindow.size > 2 &&
            elapsedSeconds - paceWindow.first().first > PACE_WINDOW_SECONDS
        ) {
            paceWindow.removeFirst()
        }
    }

    private fun updateCurrentPace() {
        trimPaceWindow()
        val oldest = paceWindow.firstOrNull()
        if (oldest == null) {
            currentPaceSecPerKm = 0.0
            return
        }
        val windowSeconds = elapsedSeconds - oldest.first
        val windowMeters = distanceMeters - oldest.second
        if (windowSeconds <= 0 || windowMeters <= 0) {
            currentPaceSecPerKm = 0.0
            return
        }
        currentPaceSecPerKm = paceSecPerKm(windowMeters, windowSeconds)

        // 표본 구간이 충분히 길 때만 최고 페이스 후보로 본다(짧은 구간은 튄다).
        if (windowMeters >= MIN_BEST_PACE_WINDOW_METERS) {
            if (bestPaceSecPerKm <= 0.0 || currentPaceSecPerKm < bestPaceSecPerKm) {
                bestPaceSecPerKm = currentPaceSecPerKm
            }
        }
    }

    /**
     * 자동 Lap 경계를 넘었으면 Lap 을 만든다.
     *
     * 신호가 오래 끊겼다가 큰 점프가 들어오면 경계를 여러 번 넘을 수 있으므로
     * 한 번에 여러 Lap 을 만든다. 한 개만 만들면 그 Lap 하나가 몇 km 짜리가 된다.
     * 점프 구간의 시간은 거리에 비례해 나눈다.
     */
    private fun checkLaps(): List<RunLap> {
        if (autoLapMeters <= 0) return emptyList()
        if (distanceMeters - lastLapDistance < autoLapMeters) return emptyList()

        val pendingDistance = distanceMeters - lastLapDistance
        val pendingDuration = elapsedSeconds - lastLapElapsed
        val created = mutableListOf<RunLap>()

        while (distanceMeters - lastLapDistance >= autoLapMeters) {
            val lapDistance = autoLapMeters.toDouble()
            // 이번 호출에서 늘어난 거리에 비례해 시간을 나눈다.
            val lapDuration = if (pendingDistance > 0) {
                (pendingDuration * (lapDistance / pendingDistance)).toLong()
            } else {
                pendingDuration
            }
            val lap = RunLap(
                lapNumber = _laps.size + 1,
                distanceMeters = lapDistance,
                durationSeconds = lapDuration,
                paceSecPerKm = paceSecPerKm(lapDistance, lapDuration),
            )
            _laps += lap
            created += lap
            lastLapDistance += lapDistance
            lastLapElapsed += lapDuration
        }
        return created
    }

    /**
     * 종료 시 남은 거리로 마지막 Lap 을 만든다.
     * 1km 를 못 채운 구간도 기록에 남기기 위해서다.
     */
    fun finalizePartialLap(): RunLap? {
        val lapDistance = distanceMeters - lastLapDistance
        if (lapDistance < MIN_PARTIAL_LAP_METERS) return null
        val lapDuration = elapsedSeconds - lastLapElapsed
        val lap = RunLap(
            lapNumber = _laps.size + 1,
            distanceMeters = lapDistance,
            durationSeconds = lapDuration,
            paceSecPerKm = paceSecPerKm(lapDistance, lapDuration),
        )
        _laps += lap
        lastLapDistance = distanceMeters
        lastLapElapsed = elapsedSeconds
        return lap
    }

    /** 아직 저장하지 않은 경로 포인트를 꺼내 간다(꺼내면 비워진다). */
    fun drainPendingPoints(): List<RunPoint> {
        if (pendingPoints.isEmpty()) return emptyList()
        val drained = pendingPoints.toList()
        pendingPoints.clear()
        return drained
    }

    companion object {
        /** 이보다 정확도가 나쁜 샘플은 무시한다. */
        const val MAX_ACCURACY_METERS = 30f

        /** 첫 위치는 위성을 막 잡은 때라 오차가 크다. 이만큼 정확해진 뒤부터 기록을 시작한다. */
        const val MAX_FIRST_FIX_ACCURACY_METERS = 20f

        /** 첫 위치가 계속 부정확할 때, 이 횟수만큼만 기다리고 그다음 위치는 그대로 시작점으로 쓴다. */
        const val FIRST_FIX_PATIENCE = 3

        /** 기기가 잰 속도의 오차가 이보다 작을 때만 그 속도를 믿고 튄 값을 가려낸다(m/s). */
        const val MAX_TRUSTED_SPEED_ERROR_MPS = 2f

        /** 튄 값 판정에서 오차 반경을 몇 배 허용할지. */
        private const val SPIKE_ACCURACY_FACTOR = 2.0

        /** 튄 값 판정에서 더 허용하는 여유 거리(m). */
        private const val SPIKE_SLACK_METERS = 10.0

        /** GPS 흔들림으로 거리가 늘어나는 것을 막는 최소 이동 거리. */
        const val MIN_DISPLACEMENT_METERS = 3.0

        /** 사람이 달릴 수 없는 속도(약 43km/h)면 튄 값으로 본다. */
        const val MAX_SPEED_MPS = 12.0

        /** 현재 페이스를 계산할 최근 구간 길이. */
        const val PACE_WINDOW_SECONDS = 30L

        /** 최고 페이스로 인정할 최소 구간 거리. */
        const val MIN_BEST_PACE_WINDOW_METERS = 100.0

        /** 마지막 자투리 Lap 을 남길 최소 거리. */
        const val MIN_PARTIAL_LAP_METERS = 50.0
    }
}
