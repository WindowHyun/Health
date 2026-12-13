package com.windowhyun.health.data.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Looper
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.Granularity
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.Priority
import com.windowhyun.health.domain.model.LocationSample
import com.windowhyun.health.domain.repository.LocationTracker
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import javax.inject.Inject
import javax.inject.Singleton

/** Fused Location Provider 기반 구현. */
@Singleton
class FusedLocationTracker @Inject constructor(
    @ApplicationContext private val context: Context,
    private val client: FusedLocationProviderClient,
) : LocationTracker {

    override fun hasLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    override fun isLocationAvailable(): Boolean {
        if (!hasLocationPermission()) return false
        val manager = context.getSystemService(LocationManager::class.java) ?: return false
        return manager.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
            manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
    }

    @SuppressLint("MissingPermission") // 호출 전에 hasLocationPermission() 으로 확인한다.
    override fun locationUpdates(intervalMillis: Long): Flow<LocationSample> = callbackFlow {
        if (!hasLocationPermission()) {
            close(SecurityException("위치 권한이 없습니다."))
            return@callbackFlow
        }

        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, intervalMillis)
            .setMinUpdateIntervalMillis(intervalMillis)
            // 네트워크(기지국 · 와이파이) 위치로 대충 때우지 않고 GPS 를 쓴다.
            .setGranularity(Granularity.GRANULARITY_FINE)
            // 위치를 모아서 늦게 주지 않는다(주기를 지켜 한 점씩).
            .setMaxUpdateDelayMillis(0)
            // 첫 위치를 기다리느라 늦게 시작하지 않는다. 정확하지 않은 점은 누적기가 버린다.
            .setWaitForAccurateLocation(false)
            .build()

        val callback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                result.locations.forEach { location ->
                    // 시작 직후 기기에 남아 있던 옛 위치가 먼저 올 수 있다. 몇 초 지난 위치는 현재 위치가 아니다.
                    if (isStale(location)) return@forEach
                    trySend(
                        LocationSample(
                            latitude = location.latitude,
                            longitude = location.longitude,
                            altitude = if (location.hasAltitude()) location.altitude else 0.0,
                            // 정확도를 모르면 0(최상)이 아니라 null 로 둔다. 0 으로 두면
                            // 품질을 알 수 없는 좌표가 노이즈 필터를 그대로 통과한다.
                            accuracyMeters = location.accuracy.takeIf { location.hasAccuracy() },
                            timestamp = location.time.takeIf { it > 0 } ?: System.currentTimeMillis(),
                            speedMps = location.speed.takeIf { location.hasSpeed() },
                            speedAccuracyMps = if (location.hasSpeed() && location.hasSpeedAccuracy()) {
                                location.speedAccuracyMetersPerSecond
                            } else {
                                null
                            },
                        ),
                    )
                }
            }
        }

        client.requestLocationUpdates(request, callback, Looper.getMainLooper())
        awaitClose { client.removeLocationUpdates(callback) }
    }

    /** 위치를 잰 지 [MAX_LOCATION_AGE_MILLIS] 이상 지났는가. 센서 시계(부팅 이후)로 잰다. */
    private fun isStale(location: Location): Boolean {
        val ageMillis = (SystemClock.elapsedRealtimeNanos() - location.elapsedRealtimeNanos) / 1_000_000
        return ageMillis > MAX_LOCATION_AGE_MILLIS
    }

    private companion object {
        const val MAX_LOCATION_AGE_MILLIS = 10_000L
    }
}
