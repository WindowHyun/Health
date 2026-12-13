package com.windowhyun.health.ui.running

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PointF
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GpsNotFixed
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.platform.LocalLifecycleOwner
import com.naver.maps.geometry.LatLng
import com.naver.maps.geometry.LatLngBounds
import com.naver.maps.map.CameraAnimation
import com.naver.maps.map.CameraPosition
import com.naver.maps.map.CameraUpdate
import com.naver.maps.map.MapView
import com.naver.maps.map.NaverMap
import com.naver.maps.map.NaverMapOptions
import com.naver.maps.map.NaverMapSdk
import com.naver.maps.map.overlay.Marker
import com.naver.maps.map.overlay.OverlayImage
import com.naver.maps.map.overlay.PathOverlay
import com.windowhyun.health.BuildConfig
import com.windowhyun.health.core.designsystem.theme.healthColors
import com.windowhyun.health.domain.model.RunPoint

/**
 * 네이버 지도 위에 러닝 경로를 그린다.
 *
 * 네이버 지도 SDK 는 네이버 클라우드 플랫폼에서 발급한 Client ID 가 있어야 지도가 뜬다
 * (local.properties 의 `naver.map.client.id`, 아래 [NaverMapSetup]). 키가 없거나 SDK 를 못 불러오는 기기에서는
 * 지도 자리에 이유를 적은 안내를 보여 준다.
 *
 * @param followLatest 기록 중에는 마지막 위치를 따라가고, 결과 화면에서는 전체 경로를 맞춰 보여 준다.
 *   손으로 지도를 옮기면 따라가기를 멈추고 "현재 위치" 버튼이 나타난다. 누르기 전에는 다시 끌고 가지 않는다.
 * @param onExpand 주면 이 지도는 **미리보기**가 된다. 손으로 옮기거나 확대할 수 없고, 탭하면 [onExpand] 를 부른다.
 *   스크롤 목록 안에서 지도를 쓰면 세로로 밀어 넘기려던 손가락이 지도를 끌어서 목록이 안 넘어가기 때문이다.
 * @param description 화면 읽기 도구가 읽어 줄 설명. 지도는 그림이라 따로 알려 주지 않으면 비어 있다.
 * @param emptyTitle 경로가 하나도 없을 때 지도 대신 보여 줄 안내. 없으면 빈 지도를 그대로 둔다.
 * @param viewport 보고 있던 자리(배율 · 중심 · 따라가기 멈춤). 지도가 화면에서 사라졌다 돌아와도 이어서 보려면
 *   화면이 [rememberRunMapViewport] 로 들고 있다가 넘긴다. 안 주면 이 지도가 떠 있는 동안만 기억한다.
 */
@SuppressLint("ClickableViewAccessibility")
@Composable
fun RunRouteMap(
    route: List<RunPoint>,
    modifier: Modifier = Modifier,
    followLatest: Boolean = false,
    onExpand: (() -> Unit)? = null,
    description: String? = null,
    emptyTitle: String? = null,
    emptyHint: String? = null,
    viewport: RunMapViewport = remember { RunMapViewport() },
    logoBottomMarginDp: Int = 0,
) {
    val context = LocalContext.current
    if (LocalInspectionMode.current) return

    val colors = MaterialTheme.colorScheme
    // 앱 안에서 고른 테마(라이트/다크/시스템)를 따른다. 시스템 설정만 보면 앱을 다크로 둔 사람에게 밝은 지도가 뜬다.
    val dark = colors.background.luminance() < 0.5f
    val accent = MaterialTheme.healthColors.accent.toArgb()
    val ink = MaterialTheme.healthColors.onAccent.toArgb()
    val density = LocalDensity.current.density
    val interactive = onExpand == null

    if (!NaverMapSetup.isConfigured(context)) {
        MapUnavailable(
            title = "지도 키가 설정되지 않았습니다",
            hint = "local.properties 에 naver.map.client.id 를 넣고 다시 빌드해 주세요.",
            route = route, modifier = modifier, onExpand = onExpand, description = description,
            emptyTitle = emptyTitle, emptyHint = emptyHint,
        )
        return
    }

    // 지도 화면은 SDK 를 불러오다 실패할 수 있다(지원하지 않는 기기 등). 그때도 앱이 멈추지 않게 안내만 보여 준다.
    val mapView = remember(interactive) {
        runCatching { MapView(context, NaverMapOptions().useTextureView(true)) }.getOrNull()
    }
    if (mapView == null) {
        MapUnavailable(
            title = "이 기기에서는 지도를 표시할 수 없습니다",
            hint = "경로 기록은 그대로 저장됩니다.",
            route = route, modifier = modifier, onExpand = onExpand, description = description,
            emptyTitle = emptyTitle, emptyHint = emptyHint,
        )
        return
    }

    var naverMap by remember(mapView) { mutableStateOf<NaverMap?>(null) }
    // 그려 둔 내용과 지도 화면은 한 쌍이다. 지도 화면을 새로 만들면 그린 기록도 새로 시작한다.
    // 배율을 이미 정해 둔 적이 있으면(숫자 화면에 갔다 돌아온 경우) 처음 배율로 되돌리지 않는다.
    val layer = remember(mapView) { RouteLayer(zoomApplied = viewport.hasZoom) }
    val followNow by rememberUpdatedState(followLatest)

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(mapView, lifecycle) {
        val forwarder = MapLifecycleForwarder(mapView)
        val observer = LifecycleEventObserver { _, event -> forwarder.on(event) }
        lifecycle.addObserver(observer)

        mapView.getMapAsync { map ->
            map.configure(interactive = interactive, dark = dark)
            if (logoBottomMarginDp > 0) {
                val m = (logoBottomMarginDp * density).toInt()
                map.uiSettings.setLogoMargin((12 * density).toInt(), 0, 0, m)
            }
            // 보던 자리가 있으면 그 자리에서 다시 시작한다.
            if (viewport.hasZoom && viewport.hasCenter) {
                map.moveCamera(
                    CameraUpdate.toCameraPosition(
                        CameraPosition(LatLng(viewport.latitude, viewport.longitude), viewport.zoom),
                    ),
                )
            } else if (viewport.hasZoom) {
                map.moveCamera(CameraUpdate.zoomTo(viewport.zoom))
            }
            layer.darkApplied = dark
            map.addOnCameraChangeListener { reason, _ ->
                // 손가락으로 움직인 때만 따라가기를 멈춘다. 코드로 옮긴 것(REASON_DEVELOPER)이나 살짝 누르기는 해당 없다.
                if (reason == CameraUpdate.REASON_GESTURE && followNow) viewport.followPaused = true
                map.writeTo(viewport)
            }
            map.addOnCameraIdleListener { map.writeTo(viewport) }
            naverMap = map
        }

        onDispose {
            // 마지막으로 보던 자리를 적어 둔다(손을 뗀 뒤 미끄러지던 움직임까지 담는다).
            naverMap?.writeTo(viewport)
            lifecycle.removeObserver(observer)
            layer.clear()
            forwarder.destroy()
        }
    }

    // 지도가 준비되는 순간 다시 그려야 하므로 상태는 SideEffect 밖(컴포지션 중)에서 읽는다.
    // SideEffect 안에서만 읽으면 값이 바뀌어도 화면이 다시 그려지지 않아 경로가 영영 올라가지 않는다.
    val readyMap = naverMap
    SideEffect {
        val map = readyMap ?: return@SideEffect
        mapView.contentDescription = description
        mapView.importantForAccessibility = when {
            // 미리보기는 위에 덮은 버튼이 설명을 대신 읽는다. 지도가 또 읽으면 두 번 들린다.
            !interactive -> View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            description != null -> View.IMPORTANT_FOR_ACCESSIBILITY_YES
            else -> View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
        }

        // 테마가 바뀐 때만 지도 스타일을 바꾼다.
        if (layer.darkApplied != dark) {
            map.applyTheme(dark)
            layer.darkApplied = dark
        }

        // 이 블록은 화면이 다시 그려질 때마다 불린다(기록 중에는 1초마다).
        // 경로가 그대로면 선을 다시 만들 것도, 지도를 다시 맞출 것도 없다. 매번 하면 점이 늘수록
        // 무거워지고, 손으로 옮기거나 확대한 지도가 1초 만에 되돌아간다.
        val key = RouteRenderKey(route.size, route.lastOrNull(), followLatest, accent, ink)
        if (key == layer.key) return@SideEffect
        layer.key = key

        layer.clear()

        val displayed = route.downsample()
        displayed.toSegments().forEach { segment ->
            if (segment.size < 2) return@forEach
            // 라임 선 둘레에 어두운 테두리를 둔다. 라임은 밝은 지도에서 혼자서는 안 보이지만
            // (흰 바탕 대비 1.3:1) 테두리가 있으면 라이트/다크 어느 지도에서도 또렷하다.
            layer.paths += PathOverlay(segment.map { LatLng(it.latitude, it.longitude) }).apply {
                width = (LINE_WIDTH_DP * density).toInt()
                outlineWidth = (OUTLINE_WIDTH_DP * density).toInt()
                color = accent
                outlineColor = ink
                this.map = map
            }
        }

        val start = route.firstOrNull()
        val end = route.lastOrNull()
        if (start != null && end != null) {
            layer.markers += dotMarker(map, start, startDot(density, ink))
            layer.markers += dotMarker(map, end, endDot(density, accent, ink, halo = followLatest))
        }

        when {
            route.isEmpty() -> Unit

            followLatest -> {
                // 배율은 처음 한 번만 맞춘다. 그 뒤로는 손으로 바꾼 배율을 그대로 둔다.
                if (!layer.zoomApplied) {
                    map.moveCamera(CameraUpdate.zoomTo(RUNNING_ZOOM))
                    viewport.zoom = RUNNING_ZOOM
                    layer.zoomApplied = true
                }
                // 손으로 옮긴 뒤에는 "현재 위치" 버튼을 누를 때까지 그 자리를 보게 둔다.
                if (!viewport.followPaused) {
                    val last = route.last()
                    map.moveCamera(CameraUpdate.scrollTo(LatLng(last.latitude, last.longitude)))
                }
            }

            route.size == 1 ->
                map.moveCamera(
                    CameraUpdate.scrollAndZoomTo(LatLng(route[0].latitude, route[0].longitude), RUNNING_ZOOM),
                )

            else -> map.fitRoute(route, paddingPx = (FIT_PADDING_DP * density).toInt())
        }
    }

    Box(modifier = modifier) {
        AndroidView(factory = { mapView }, modifier = Modifier.fillMaxSize())

        if (route.isEmpty() && emptyTitle != null) {
            EmptyMapCover(title = emptyTitle, hint = emptyHint)
        }

        if (onExpand != null) {
            ExpandCover(description = description, onExpand = onExpand)
        }

        if (followLatest && interactive && viewport.followPaused && route.isNotEmpty()) {
            FilledIconButton(
                onClick = {
                    viewport.followPaused = false
                    route.lastOrNull()?.let {
                        naverMap?.moveCamera(
                            CameraUpdate.scrollTo(LatLng(it.latitude, it.longitude)).animate(CameraAnimation.Easing),
                        )
                    }
                },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(12.dp)
                    .size(48.dp),
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = MaterialTheme.healthColors.accent,
                    contentColor = MaterialTheme.healthColors.onAccent,
                ),
            ) {
                Icon(Icons.Filled.MyLocation, contentDescription = "현재 위치로 이동")
            }
        }
        // 지도 출처와 로고는 SDK 가 지도 위에 직접 그린다.
    }
}

/**
 * 지도를 띄울 수 없을 때(키 없음 · SDK 를 못 불러옴) 지도 자리에 보여 주는 안내.
 * 경로가 비어 있으면 평소처럼 "GPS 를 찾는 중" 안내를, 미리보기라면 "크게 보기" 덮개를 그대로 둔다.
 */
@Composable
private fun MapUnavailable(
    title: String,
    hint: String,
    route: List<RunPoint>,
    modifier: Modifier,
    onExpand: (() -> Unit)?,
    description: String?,
    emptyTitle: String?,
    emptyHint: String?,
) {
    Box(modifier = modifier) {
        if (route.isEmpty() && emptyTitle != null) {
            EmptyMapCover(title = emptyTitle, hint = emptyHint)
        } else {
            EmptyMapCover(title = title, hint = hint)
        }
        if (onExpand != null) ExpandCover(description = description, onExpand = onExpand)
    }
}

/** 경로가 아직 없을 때(첫 GPS 를 기다리는 중이거나 기록된 경로가 없을 때) 세계 지도 대신 보여 주는 안내. */
@Composable
private fun EmptyMapCover(title: String, hint: String?, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(24.dp)
            // 나타나는 순간 화면 읽기 도구가 읽어 준다(달리는 중에는 화면을 안 보기 때문).
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = Icons.Filled.GpsNotFixed,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(28.dp),
        )
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 8.dp),
        )
        if (hint != null) {
            Text(
                text = hint,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

/**
 * 미리보기 지도 위에 덮는 투명한 버튼. 지도보다 위에 있어서 터치가 지도까지 가지 않고,
 * 손가락을 끌면 그대로 바깥 목록이 넘어간다.
 */
@Composable
private fun ExpandCover(description: String?, onExpand: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .semantics { description?.let { this.contentDescription = it } }
            .clickable(onClickLabel = "지도 크게 보기", role = Role.Button, onClick = onExpand),
    )
    // 눈으로 보이는 안내. 버튼 자체는 위의 덮개가 맡는다.
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.BottomEnd) {
        Row(
            modifier = Modifier
                .padding(8.dp)
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.9f), MaterialTheme.shapes.small)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Filled.OpenInFull,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(14.dp),
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = "크게 보기",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

/**
 * 지금 지도에 그려 둔 내용. 같으면 다시 그리지 않는다. 경로는 뒤에만 붙으므로 개수와 끝 점으로 가린다.
 * 테마(라이트/다크)는 지도 스타일만 바꾸므로 여기에 넣지 않는다.
 */
private data class RouteRenderKey(
    val size: Int,
    val last: RunPoint?,
    val followLatest: Boolean,
    val lineColor: Int,
    val casingColor: Int,
)

/** 지도에 올려 둔 경로 선과 점, 그리고 처음 배율을 맞췄는지. */
private class RouteLayer(var zoomApplied: Boolean = false) {
    var key: RouteRenderKey? = null
    var darkApplied: Boolean? = null
    val paths = mutableListOf<PathOverlay>()
    val markers = mutableListOf<Marker>()

    fun clear() {
        paths.forEach { it.map = null }
        markers.forEach { it.map = null }
        paths.clear()
        markers.clear()
    }
}

/**
 * 네이버 지도 [MapView] 는 화면의 생명주기를 직접 전달해 줘야 한다. 순서가 어긋나면(이미 파괴된 뒤 다시 파괴 등)
 * SDK 가 오류를 내므로 어디까지 전달했는지 적어 두고 한 번씩만 보낸다.
 */
private class MapLifecycleForwarder(private val view: MapView) {
    private var created = false
    private var started = false
    private var resumed = false
    private var destroyed = false

    fun on(event: Lifecycle.Event) {
        if (destroyed) return
        when (event) {
            Lifecycle.Event.ON_CREATE -> if (!created) { view.onCreate(null); created = true }
            Lifecycle.Event.ON_START -> { ensureCreated(); if (!started) { view.onStart(); started = true } }
            Lifecycle.Event.ON_RESUME -> {
                ensureCreated()
                if (!started) { view.onStart(); started = true }
                if (!resumed) { view.onResume(); resumed = true }
            }
            Lifecycle.Event.ON_PAUSE -> if (resumed) { view.onPause(); resumed = false }
            Lifecycle.Event.ON_STOP -> if (started) { view.onStop(); started = false }
            Lifecycle.Event.ON_DESTROY -> destroy()
            else -> Unit
        }
    }

    /** 화면에서 지도가 빠질 때. 아직 켜져 있으면 끄고 파괴한다. */
    fun destroy() {
        if (destroyed) return
        if (resumed) { view.onPause(); resumed = false }
        if (started) { view.onStop(); started = false }
        if (created) view.onDestroy()
        destroyed = true
    }

    private fun ensureCreated() {
        if (!created) { view.onCreate(null); created = true }
    }
}

/** 지도에서 쓰지 않는 조작과 버튼을 끈다. 러닝 지도는 북쪽이 위인 평면 지도면 충분하다. */
private fun NaverMap.configure(interactive: Boolean, dark: Boolean) {
    uiSettings.apply {
        isZoomControlEnabled = false
        isCompassEnabled = false
        isScaleBarEnabled = false
        isLocationButtonEnabled = false
        isIndoorLevelPickerEnabled = false
        isRotateGesturesEnabled = false
        isTiltGesturesEnabled = false
        isScrollGesturesEnabled = interactive
        isZoomGesturesEnabled = interactive
        isStopGesturesEnabled = interactive
        isLogoClickEnabled = interactive
    }
    isIndoorEnabled = false
    applyTheme(dark)
}

/** 다크 모드에서는 야간 지도를 쓴다. */
private fun NaverMap.applyTheme(dark: Boolean) {
    mapType = if (dark) NaverMap.MapType.Navi else NaverMap.MapType.Basic
    isNightModeEnabled = dark
}

/** 지금 보고 있는 자리를 [viewport] 에 적어 둔다. */
private fun NaverMap.writeTo(viewport: RunMapViewport) {
    val position = cameraPosition
    viewport.zoom = position.zoom
    viewport.latitude = position.target.latitude
    viewport.longitude = position.target.longitude
}

private fun dotMarker(map: NaverMap, at: RunPoint, bitmap: Bitmap): Marker =
    Marker().apply {
        position = LatLng(at.latitude, at.longitude)
        icon = OverlayImage.fromBitmap(bitmap)
        width = bitmap.width
        height = bitmap.height
        anchor = PointF(0.5f, 0.5f)
        isForceShowIcon = true
        isFlat = false
        // 눌러서 하는 동작이 없고, 기본 말풍선도 없다.
        isHideCollidedSymbols = false
        this.map = map
    }

/**
 * 시작 점: 속이 빈 점(흰 면 + 어두운 테두리).
 *
 * 색만으로 구분하지 않는다. 시작은 속이 빈 점, 끝은 속이 찬 점이다. 빨강은 쓰지 않는다.
 * 앱에서 빨강은 "정지 · 오류"라서 달리는 내 위치에 쓰면 읽는 뜻이 어긋난다.
 * 크기는 모두 dp 를 화면 밀도로 곱한 px 이다(그냥 px 로 그리면 밀도 높은 폰에서 점이 작아진다).
 */
private fun startDot(density: Float, ink: Int): Bitmap {
    val radius = START_RADIUS_DP * density
    val border = DOT_BORDER_DP * density
    val size = ((radius + border) * 2).toInt() + 2
    return drawDots(size) { canvas, cx, cy, fill, stroke ->
        circle(canvas, cx, cy, radius, border, fill = Color.WHITE, stroke = ink, fillPaint = fill, strokePaint = stroke)
    }
}

/** 끝(기록 중에는 현재 위치) 점: 속이 찬 점(어두운 면 + 흰 테두리 + 라임 중심). 기록 중에는 둘레에 라임 후광. */
private fun endDot(density: Float, accent: Int, ink: Int, halo: Boolean): Bitmap {
    val radius = END_RADIUS_DP * density
    val border = DOT_BORDER_DP * density
    val haloRadius = HALO_RADIUS_DP * density
    val size = (((if (halo) haloRadius else radius + border)) * 2).toInt() + 2
    return drawDots(size) { canvas, cx, cy, fill, stroke ->
        if (halo) {
            fill.color = accent
            fill.alpha = HALO_ALPHA
            canvas.drawCircle(cx, cy, haloRadius, fill)
            fill.alpha = 255
        }
        circle(canvas, cx, cy, radius, border, fill = ink, stroke = Color.WHITE, fillPaint = fill, strokePaint = stroke)
        fill.color = accent
        canvas.drawCircle(cx, cy, END_CORE_RADIUS_DP * density, fill)
    }
}

private fun drawDots(size: Int, block: (Canvas, Float, Float, Paint, Paint) -> Unit): Bitmap {
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    block(Canvas(bitmap), size / 2f, size / 2f, fill, stroke)
    return bitmap
}

private fun circle(
    canvas: Canvas,
    cx: Float,
    cy: Float,
    radius: Float,
    border: Float,
    fill: Int,
    stroke: Int,
    fillPaint: Paint,
    strokePaint: Paint,
) {
    fillPaint.color = fill
    canvas.drawCircle(cx, cy, radius, fillPaint)
    strokePaint.color = stroke
    strokePaint.strokeWidth = border
    canvas.drawCircle(cx, cy, radius, strokePaint)
}

/**
 * 화면에 그릴 점 수를 [MAX_DISPLAY_POINTS] 이하로 줄인다.
 *
 * 긴 러닝은 점이 수천 개가 되는데, 기록 중에는 1초마다 다시 그리므로
 * 그대로 두면 점점 무거워진다. 시작/끝과 구간 시작점은 항상 남긴다.
 */
private fun List<RunPoint>.downsample(): List<RunPoint> {
    if (size <= MAX_DISPLAY_POINTS) return this
    val step = size / MAX_DISPLAY_POINTS + 1
    return filterIndexed { index, point ->
        index == 0 || index == lastIndex || point.isSegmentStart || index % step == 0
    }
}

/** 일시정지로 끊긴 지점에서 선을 나눈다. */
private fun List<RunPoint>.toSegments(): List<List<RunPoint>> {
    if (isEmpty()) return emptyList()
    val segments = mutableListOf<MutableList<RunPoint>>()
    forEachIndexed { index, point ->
        if (index == 0 || point.isSegmentStart || segments.isEmpty()) {
            segments += mutableListOf(point)
        } else {
            segments.last() += point
        }
    }
    return segments
}

/**
 * 경로 전체가 화면에 들어오도록 맞춘다.
 *
 * 아주 짧은 러닝(수십 미터)은 그대로 맞추면 최대 배율까지 당겨져서
 * 주변이 하나도 안 보인다. 최소 범위를 두어 주변 지형이 같이 보이게 한다.
 */
private fun NaverMap.fitRoute(route: List<RunPoint>, paddingPx: Int) {
    val latitudes = route.map { it.latitude }
    val longitudes = route.map { it.longitude }
    val centerLat = latitudes.average()
    val centerLon = longitudes.average()

    val halfLatSpan = maxOf((latitudes.max() - latitudes.min()) / 2, MIN_HALF_SPAN_DEGREES)
    val halfLonSpan = maxOf((longitudes.max() - longitudes.min()) / 2, MIN_HALF_SPAN_DEGREES)

    val bounds = LatLngBounds(
        LatLng(centerLat - halfLatSpan, centerLon - halfLonSpan),
        LatLng(centerLat + halfLatSpan, centerLon + halfLonSpan),
    )
    moveCamera(CameraUpdate.fitBounds(bounds, paddingPx))
}

/**
 * 네이버 지도 SDK 를 앱에 연결한다. Client ID 는 빌드 때 `local.properties` 의 `naver.map.client.id` 에서 들어온다
 * (저장소에 올라가지 않는다). 인증에 실패하면 [authError] 에 오류 코드가 남는다.
 */
internal object NaverMapSetup {
    /** 마지막 인증 실패의 오류 코드. 없으면 null. */
    var authError: String? by mutableStateOf(null)
        private set

    private var initialized = false

    /** Client ID 가 있으면 SDK 에 알려 주고 true. 없으면 false(지도를 띄우지 않는다). */
    fun isConfigured(context: Context): Boolean {
        val id = BuildConfig.NAVER_MAP_CLIENT_ID
        if (id.isBlank()) return false
        // 네이티브 SDK 는 JVM 단위 테스트(Robolectric)에서 불러올 수 없어 키가 있어도 안내 화면으로 대신한다.
        if (Build.FINGERPRINT == "robolectric") return false
        if (!initialized) {
            val sdk = NaverMapSdk.getInstance(context.applicationContext)
            sdk.client = NaverMapSdk.NcpKeyClient(id)
            sdk.onAuthFailedListener = NaverMapSdk.OnAuthFailedListener { error ->
                authError = error.errorCode ?: error.javaClass.simpleName
            }
            initialized = true
        }
        return true
    }
}

/** 러닝 중 기본 배율. 주변 길이 읽히는 정도. */
private const val RUNNING_ZOOM = 17.0

/** 경로 선 굵기(dp). 어두운 테두리가 라임 선보다 양쪽으로 2dp 씩 더 나온다. */
private const val LINE_WIDTH_DP = 5f
private const val OUTLINE_WIDTH_DP = 2f

private const val START_RADIUS_DP = 6f
private const val END_RADIUS_DP = 8f
private const val END_CORE_RADIUS_DP = 3f
private const val HALO_RADIUS_DP = 18f
private const val HALO_ALPHA = 100
private const val DOT_BORDER_DP = 2.5f

/** 경로 전체를 맞출 때 가장자리에 남기는 여백. */
private const val FIT_PADDING_DP = 32f

/** 약 55m. 이보다 짧은 러닝도 주변이 보이도록 범위를 넓힌다. */
private const val MIN_HALF_SPAN_DEGREES = 0.00025

private const val MAX_DISPLAY_POINTS = 600
