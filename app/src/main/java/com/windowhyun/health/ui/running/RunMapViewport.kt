package com.windowhyun.health.ui.running

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue

/**
 * 지도가 보고 있던 자리(배율 · 중심)와 "따라가기를 멈췄는지".
 *
 * 러닝 중에는 숫자 화면과 지도 화면을 오간다. 지도 화면은 숫자 화면으로 가면 화면에서 사라졌다가
 * 돌아올 때 새로 만들어지므로, 이 기억을 지도 바깥(화면)에서 들고 있어야 손으로 확대하거나 옮겨 둔 자리를
 * 그대로 이어서 볼 수 있다. 없으면 숫자 한 번 보고 돌아올 때마다 배율이 처음으로 돌아가 있다.
 */
@Stable
class RunMapViewport internal constructor(
    zoom: Double = Double.NaN,
    latitude: Double = Double.NaN,
    longitude: Double = Double.NaN,
    followPaused: Boolean = false,
) {
    /** 배율. 아직 정해진 적이 없으면 NaN. */
    internal var zoom: Double = zoom

    /** 중심의 위도 · 경도. 아직 정해진 적이 없으면 NaN. */
    internal var latitude: Double = latitude
    internal var longitude: Double = longitude

    /** 손으로 지도를 옮겨서 현재 위치 따라가기를 멈춘 상태. "현재 위치" 버튼을 눌러야 풀린다. */
    var followPaused: Boolean by mutableStateOf(followPaused)
        internal set

    internal val hasZoom: Boolean get() = !zoom.isNaN()
    internal val hasCenter: Boolean get() = !latitude.isNaN() && !longitude.isNaN()

    internal companion object {
        val Saver = listSaver<RunMapViewport, Any>(
            save = { listOf(it.zoom, it.latitude, it.longitude, it.followPaused) },
            restore = { RunMapViewport(it[0] as Double, it[1] as Double, it[2] as Double, it[3] as Boolean) },
        )
    }
}

/** 화면이 다시 만들어져도(글자 크기나 다크 모드를 바꾸는 등) 이어지도록 저장해 두는 [RunMapViewport]. */
@Composable
fun rememberRunMapViewport(): RunMapViewport =
    rememberSaveable(saver = RunMapViewport.Saver) { RunMapViewport() }
