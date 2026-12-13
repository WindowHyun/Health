package com.windowhyun.health.ui.running

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Point
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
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
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.windowhyun.health.BuildConfig
import com.windowhyun.health.core.designsystem.theme.healthColors
import com.windowhyun.health.domain.model.RunPoint
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapListener
import org.osmdroid.events.ScrollEvent
import org.osmdroid.events.ZoomEvent
import org.osmdroid.tileprovider.tilesource.ITileSource
import org.osmdroid.tileprovider.tilesource.XYTileSource
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.Projection
import org.osmdroid.views.overlay.Overlay
import org.osmdroid.views.overlay.Polyline
import kotlin.math.hypot

/**
 * OpenStreetMap 데이터 위에 러닝 경로를 그린다.
 *
 * 지도 SDK 로 osmdroid 를 쓰는 이유:
 * - API 키와 결제 계정이 필요 없어 설치하면 바로 지도가 뜬다
 * - 받은 타일을 기기에 캐시하므로 한 번 본 지역은 오프라인에서도 보인다
 *
 * 타일을 못 받는 상황(오프라인 등)에서도 **경로 선과 시작/끝 표시는 그대로 보인다.**
 * 배경만 비어 있을 뿐 어디를 어떻게 달렸는지는 확인할 수 있다.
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
// 터치는 "손으로 지도를 옮겼다"는 것만 적고 지도에 그대로 넘긴다. 눌러서 하는 동작이 없다.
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
) {
    val context = LocalContext.current
    if (LocalInspectionMode.current) return

    val colors = MaterialTheme.colorScheme
    // 앱 안에서 고른 테마(라이트/다크/시스템)를 따른다. 시스템 설정만 보면 앱을 다크로 둔 사람에게 밝은 지도가 뜬다.
    val dark = colors.background.luminance() < 0.5f
    val accent = MaterialTheme.healthColors.accent.toArgb()
    val ink = MaterialTheme.healthColors.onAccent.toArgb()
    // 타일을 아직 못 받았을 때 배경. osmdroid 기본값은 분홍빛 격자라
    // "고장난 화면"처럼 보이므로 앱 배경색으로 바꾼다.
    val emptyTileColor = colors.surfaceVariant.toArgb()
    val density = LocalDensity.current.density
    val interactive = onExpand == null

    // 그려 둔 내용과 지도 화면은 한 쌍이다. 지도 화면을 새로 만들면 그린 기록도 새로 시작한다.
    // 배율을 이미 정해 둔 적이 있으면(숫자 화면에 갔다 돌아온 경우) 처음 배율로 되돌리지 않는다.
    val renderState = remember(interactive) { RouteRenderState(zoomApplied = viewport.hasZoom) }

    val mapView = remember(interactive) {
        initOsmdroid(context)
        val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
        MapView(context).apply {
            setTileSource(cartoTiles(dark))
            renderState.dark = dark
            setMultiTouchControls(interactive)
            setUseDataConnection(true)
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            isTilesScaledToDpi = true
            overlayManager.tilesOverlay.setLoadingBackgroundColor(emptyTileColor)
            overlayManager.tilesOverlay.setLoadingLineColor(emptyTileColor)
            // 보던 자리가 있으면 그 자리에서 다시 시작한다. 크기가 정해지기 전에 불러도 osmdroid 가 첫 배치 때 적용한다.
            if (viewport.hasZoom) controller.setZoom(viewport.zoom)
            if (viewport.hasCenter) controller.setCenter(GeoPoint(viewport.latitude, viewport.longitude))
            addMapListener(object : MapListener {
                override fun onScroll(event: ScrollEvent?): Boolean {
                    writeTo(viewport)
                    return false
                }

                override fun onZoom(event: ZoomEvent?): Boolean {
                    writeTo(viewport)
                    return false
                }
            })
            setOnTouchListener { _, event ->
                // 살짝 눌렀을 뿐이면 따라가기를 멈추지 않는다. 손가락이 움직였거나 두 손가락을 댔을 때만.
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> renderState.rememberDown(event.x, event.y)
                    MotionEvent.ACTION_POINTER_DOWN -> viewport.followPaused = true
                    MotionEvent.ACTION_MOVE ->
                        if (renderState.movedBeyond(event.x, event.y, touchSlop.toFloat())) {
                            viewport.followPaused = true
                        }
                }
                false
            }
        }
    }

    DisposableEffect(mapView) {
        mapView.onResume()
        onDispose {
            // 마지막으로 보던 자리를 적어 둔다(손을 뗀 뒤 미끄러지던 움직임까지 담는다).
            mapView.writeTo(viewport)
            mapView.onPause()
            mapView.onDetach()
        }
    }

    Box(modifier = modifier) {
        AndroidView(
            factory = { mapView },
            modifier = Modifier.fillMaxSize(),
            update = update@{ view ->
                view.contentDescription = description
                view.importantForAccessibility = when {
                    // 미리보기는 위에 덮은 버튼이 설명을 대신 읽는다. 지도가 또 읽으면 두 번 들린다.
                    !interactive -> View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                    description != null -> View.IMPORTANT_FOR_ACCESSIBILITY_YES
                    else -> View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
                }

                // update 는 이 화면이 다시 그려질 때마다 불린다(기록 중에는 1초마다).
                // 경로가 그대로면 선을 다시 만들 것도, 지도를 다시 맞출 것도 없다. 매번 하면 점이 늘수록
                // 무거워지고, 손으로 옮기거나 확대한 지도가 1초 만에 되돌아간다.
                val key = RouteRenderKey(route.size, route.lastOrNull(), followLatest, accent, ink, dark)
                if (key == renderState.key) return@update
                renderState.key = key

                // 타일 공급원은 테마가 바뀐 때만 바꾼다(바꾸면 받아 둔 화면이 비워진다).
                if (renderState.dark != dark) {
                    view.setTileSource(cartoTiles(dark))
                    renderState.dark = dark
                }

                view.overlays.clear()

                val displayed = route.downsample()
                displayed.toSegments().forEach { segment ->
                    if (segment.size < 2) return@forEach
                    val points = segment.map { GeoPoint(it.latitude, it.longitude) }
                    // 어두운 테두리를 먼저 깔고 그 위에 라임 선을 얹는다. 라임은 밝은 지도에서 혼자서는 안 보이지만
                    // (흰 바탕 대비 1.3:1) 테두리가 있으면 라이트/다크 어느 지도에서도 또렷하다.
                    view.overlays.add(routeLine(view, points, ink, CASING_WIDTH_DP * density))
                    view.overlays.add(routeLine(view, points, accent, LINE_WIDTH_DP * density))
                }

                val start = route.firstOrNull()
                val end = route.lastOrNull()
                if (start != null && end != null) {
                    view.overlays.add(
                        EndpointsOverlay(
                            start = start,
                            end = end,
                            showHalo = followLatest,
                            density = density,
                            accent = accent,
                            ink = ink,
                        ),
                    )
                }

                when {
                    route.isEmpty() -> Unit

                    followLatest -> {
                        // 배율은 처음 한 번만 맞춘다. 그 뒤로는 손으로 바꾼 배율을 그대로 둔다.
                        if (!renderState.zoomApplied) {
                            view.controller.setZoom(RUNNING_ZOOM)
                            viewport.zoom = RUNNING_ZOOM
                            renderState.zoomApplied = true
                        }
                        // 손으로 옮긴 뒤에는 "현재 위치" 버튼을 누를 때까지 그 자리를 보게 둔다.
                        if (!viewport.followPaused) {
                            val last = route.last()
                            view.controller.setCenter(GeoPoint(last.latitude, last.longitude))
                        }
                    }

                    route.size == 1 -> {
                        view.controller.setZoom(RUNNING_ZOOM)
                        view.controller.setCenter(GeoPoint(route[0].latitude, route[0].longitude))
                    }

                    else -> view.zoomToRoute(route)
                }
                view.invalidate()
            },
        )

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
                    route.lastOrNull()?.let { mapView.controller.animateTo(GeoPoint(it.latitude, it.longitude)) }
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

        MapAttribution(modifier = Modifier.align(Alignment.BottomStart))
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
 * 지도 데이터 출처. OpenStreetMap 과 CARTO 타일은 지도 위에 출처를 보여 주는 것이 사용 조건이다.
 * 눌러서 저작권 안내를 열 수 있게 하고, 글자가 작은 대신 누르는 자리는 48dp 로 잡는다.
 */
@Composable
private fun MapAttribution(modifier: Modifier = Modifier) {
    val uriHandler = LocalUriHandler.current
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clickable(onClickLabel = "지도 저작권 안내 열기", role = Role.Button) {
                // 브라우저가 없는 기기에서는 열 곳이 없을 뿐 앱이 멈출 일은 아니다.
                runCatching { uriHandler.openUri(OSM_COPYRIGHT_URL) }
            },
        contentAlignment = Alignment.BottomStart,
    ) {
        Text(
            text = "© OpenStreetMap © CARTO",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .padding(4.dp)
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f), MaterialTheme.shapes.extraSmall)
                .padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

/** 지금 지도에 그려 둔 내용. 같으면 다시 그리지 않는다. 경로는 뒤에만 붙으므로 개수와 끝 점으로 가린다. */
private data class RouteRenderKey(
    val size: Int,
    val last: RunPoint?,
    val followLatest: Boolean,
    val lineColor: Int,
    val casingColor: Int,
    val dark: Boolean,
)

private class RouteRenderState(var zoomApplied: Boolean = false) {
    var key: RouteRenderKey? = null
    var dark: Boolean? = null

    private var downX = 0f
    private var downY = 0f

    fun rememberDown(x: Float, y: Float) {
        downX = x
        downY = y
    }

    fun movedBeyond(x: Float, y: Float, slop: Float): Boolean = hypot(x - downX, y - downY) > slop
}

/**
 * 지금 보고 있는 자리를 [viewport] 에 적어 둔다. 지도 크기가 정해지기 전의 중심은 엉뚱한 값이라 건너뛴다.
 * 배율은 크기와 상관없이 믿을 수 있다.
 */
private fun MapView.writeTo(viewport: RunMapViewport) {
    viewport.zoom = zoomLevelDouble
    if (width > 0 && height > 0) {
        val center = mapCenter
        viewport.latitude = center.latitude
        viewport.longitude = center.longitude
    }
}

private fun routeLine(view: MapView, points: List<GeoPoint>, color: Int, widthPx: Float): Polyline =
    Polyline(view).apply {
        setPoints(points)
        outlinePaint.color = color
        outlinePaint.strokeWidth = widthPx
        outlinePaint.strokeCap = Paint.Cap.ROUND
        outlinePaint.strokeJoin = Paint.Join.ROUND
        outlinePaint.isAntiAlias = true
        // 기본 동작은 탭하면 빈 말풍선(InfoWindow)을 띄운다.
        // 보여 줄 내용이 없으므로 탭을 아예 무시한다.
        setOnClickListener { _, _, _ -> false }
        infoWindow = null
    }

/**
 * 시작 점과 끝(기록 중에는 현재 위치) 점.
 *
 * 색만으로 구분하지 않는다. 시작은 속이 빈 점(흰 면 + 검은 테두리), 끝은 속이 찬 점(검은 면 + 흰 테두리 +
 * 라임 중심)이다. 빨강은 쓰지 않는다. 앱에서 빨강은 "정지 · 오류"라서 달리는 내 위치에 쓰면 읽는 뜻이 어긋난다.
 * 기록 중에는 끝 점 둘레에 라임 후광을 둘러 "지금 여기"가 한눈에 들어오게 한다.
 *
 * osmdroid 의 Marker 를 쓰지 않는 이유: Marker 는 기본 InfoWindow 를 달고 다녀서
 * 탭했을 때 빈 말풍선이 뜬다. 점 두 개를 그리는 데 그런 기능은 필요 없다.
 * 크기는 모두 dp 를 화면 밀도로 곱한 px 이다(그냥 px 로 그리면 밀도 높은 폰에서 점이 작아진다).
 */
private class EndpointsOverlay(
    private val start: RunPoint,
    private val end: RunPoint,
    private val showHalo: Boolean,
    private val density: Float,
    private val accent: Int,
    private val ink: Int,
) : Overlay() {

    private val fillPaint = Paint().apply {
        isAntiAlias = true
        style = Paint.Style.FILL
    }
    private val strokePaint = Paint().apply {
        isAntiAlias = true
        style = Paint.Style.STROKE
        strokeWidth = DOT_BORDER_DP * density
    }
    private val point = Point()

    override fun draw(canvas: Canvas, projection: Projection) {
        // 시작: 속이 빈 점
        locate(projection, start)
        circle(canvas, START_RADIUS_DP, fill = Color.WHITE, stroke = ink)

        locate(projection, end)
        if (showHalo) {
            fillPaint.color = accent
            fillPaint.alpha = HALO_ALPHA
            canvas.drawCircle(point.x.toFloat(), point.y.toFloat(), HALO_RADIUS_DP * density, fillPaint)
            fillPaint.alpha = 255
        }
        // 끝: 속이 찬 점
        circle(canvas, END_RADIUS_DP, fill = ink, stroke = Color.WHITE)
        fillPaint.color = accent
        canvas.drawCircle(point.x.toFloat(), point.y.toFloat(), END_CORE_RADIUS_DP * density, fillPaint)
    }

    private fun locate(projection: Projection, at: RunPoint) {
        projection.toPixels(GeoPoint(at.latitude, at.longitude), point)
    }

    private fun circle(canvas: Canvas, radiusDp: Float, fill: Int, stroke: Int) {
        val radius = radiusDp * density
        fillPaint.color = fill
        canvas.drawCircle(point.x.toFloat(), point.y.toFloat(), radius, fillPaint)
        strokePaint.color = stroke
        canvas.drawCircle(point.x.toFloat(), point.y.toFloat(), radius, strokePaint)
    }

    private companion object {
        const val START_RADIUS_DP = 6f
        const val END_RADIUS_DP = 8f
        const val END_CORE_RADIUS_DP = 3f
        const val HALO_RADIUS_DP = 18f
        const val HALO_ALPHA = 100
        const val DOT_BORDER_DP = 2.5f
    }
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
private fun MapView.zoomToRoute(route: List<RunPoint>) {
    val latitudes = route.map { it.latitude }
    val longitudes = route.map { it.longitude }
    val centerLat = latitudes.average()
    val centerLon = longitudes.average()

    val halfLatSpan = maxOf((latitudes.max() - latitudes.min()) / 2, MIN_HALF_SPAN_DEGREES)
    val halfLonSpan = maxOf((longitudes.max() - longitudes.min()) / 2, MIN_HALF_SPAN_DEGREES)

    val box = BoundingBox(
        centerLat + halfLatSpan,
        centerLon + halfLonSpan,
        centerLat - halfLatSpan,
        centerLon - halfLonSpan,
    )
    // 레이아웃이 아직 안 잡혔으면 zoomToBoundingBox 가 무시되므로 post 로 미룬다.
    post { zoomToBoundingBox(box.increaseByScale(1.2f), false, 0, MAX_ZOOM, null) }
}

/**
 * CARTO 베이스맵(OSM 데이터 기반). 기본 OSM 타일보다 색이 차분하고 글자가 깔끔하며 API 키가 필요 없다.
 * 라이트는 Voyager, 다크 모드는 Dark Matter.
 * 출처 표기([MapAttribution])가 사용 조건이다. 상업적으로 배포할 때는 CARTO 의 이용 약관(무료 한도 포함)을 확인해야 한다.
 */
private fun cartoTiles(dark: Boolean): ITileSource {
    val name = if (dark) "CartoDark" else "CartoVoyager"
    val base = if (dark) {
        "https://basemaps.cartocdn.com/dark_all/"
    } else {
        "https://basemaps.cartocdn.com/rastertiles/voyager/"
    }
    return XYTileSource(name, 0, 19, 256, ".png", arrayOf(base), "© OpenStreetMap contributors © CARTO")
}

/** osmdroid 는 전역 설정을 한 번 해 주어야 타일 캐시를 쓸 수 있다. */
private fun initOsmdroid(context: Context) {
    val configuration = Configuration.getInstance()
    // osmdroid 전용 SharedPreferences 를 쓴다(앱 기본 설정과 섞이지 않게).
    configuration.load(context, context.getSharedPreferences(OSMDROID_PREFS, Context.MODE_PRIVATE))

    // OSM 타일 서버 정책상 앱을 구분할 수 있는 User-Agent 를 반드시 지정해야 한다.
    // 패키지명만 보내면 거부당할 수 있어 앱 이름과 버전까지 붙인다.
    configuration.userAgentValue =
        "HealthTracker/${BuildConfig.VERSION_NAME} (${BuildConfig.APPLICATION_ID})"

    // 캐시 경로를 직접 지정하면 osmdroid 가 디렉터리를 만들어 주지 않는다.
    // 없는 폴더를 가리키면 타일이 저장되지 않아 매번 다시 받게 되므로 직접 만든다.
    val basePath = context.getExternalFilesDir(null) ?: context.filesDir
    val tileCache = basePath.resolve("osmdroid/tiles")
    if (tileCache.exists() || tileCache.mkdirs()) {
        configuration.osmdroidBasePath = basePath.resolve("osmdroid")
        configuration.osmdroidTileCache = tileCache
    }
}

private const val OSMDROID_PREFS = "osmdroid"
private const val OSM_COPYRIGHT_URL = "https://www.openstreetmap.org/copyright"
private const val RUNNING_ZOOM = 17.0

/** 경로 선 굵기(dp). 어두운 테두리가 라임 선보다 양쪽으로 2dp 씩 더 나온다. */
private const val LINE_WIDTH_DP = 5f
private const val CASING_WIDTH_DP = 9f

/** OSM 타일이 존재하는 최대 배율은 19 이지만, 18 이 주변 파악에 더 낫다. */
private const val MAX_ZOOM = 18.0

/** 약 55m. 이보다 짧은 러닝도 주변이 보이도록 범위를 넓힌다. */
private const val MIN_HALF_SPAN_DEGREES = 0.00025

private const val MAX_DISPLAY_POINTS = 600
