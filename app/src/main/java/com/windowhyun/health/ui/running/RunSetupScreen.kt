package com.windowhyun.health.ui.running

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.GpsOff
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.windowhyun.health.core.designsystem.theme.healthColors
import com.windowhyun.health.domain.model.RunGoalType
import com.windowhyun.health.ui.components.HealthButton
import com.windowhyun.health.ui.components.HealthOutlinedButton
import com.windowhyun.health.ui.components.MetricValue
import com.windowhyun.health.ui.components.SectionLabel

/**
 * 러닝 시작 화면.
 *
 * 시작 전에 확인해야 하는 것(권한 · GPS · 목표)을 한 화면에 모아 두고,
 * 조건이 갖춰지면 큰 시작 버튼 하나만 누르면 되도록 한다.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RunSetupScreen(
    onRunStarted: () -> Unit,
    viewModel: RunSetupViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val activity = remember(context) { context.findActivity() }

    // 위치 권한을 물었는데도 허용되지 않았고 더는 허용 창이 뜨지 않는 상태(두 번 거부했거나 "다시 묻지 않음").
    // 이때 "권한 허용하기" 를 눌러도 아무 일도 안 일어나므로 앱 설정으로 보내야 한다.
    var locationBlocked by rememberSaveable { mutableStateOf(false) }
    // 시작할 때 걸음 수 · 알림 권한을 이미 한 번 물었는가.
    var askedOptional by rememberSaveable { mutableStateOf(false) }

    // 위치만 먼저 묻는다. 위치 안내 문구 아래에서 신체활동 · 알림까지 한꺼번에 물으면 왜 필요한지 알 수 없다.
    val locationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        viewModel.refreshLocationStatus()
        // 비어 있으면 요청이 중간에 취소된 것이라 판단할 수 없다.
        if (result.isNotEmpty()) {
            val granted = LOCATION_PERMISSIONS.any { result[it] == true }
            locationBlocked = !granted && activity != null &&
                LOCATION_PERMISSIONS.none { ActivityCompat.shouldShowRequestPermissionRationale(activity, it) }
        }
    }

    // 걸음 수(신체활동)와 알림은 러닝을 시작하는 순간에 묻는다. 거부해도 러닝 기록은 그대로 된다.
    val optionalPermissions = remember {
        buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) add(Manifest.permission.ACTIVITY_RECOGNITION)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    val optionalLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        viewModel.refreshLocationStatus()
        viewModel.startRun()
    }
    val onStart = {
        val missing = optionalPermissions.filter {
            ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isEmpty() || askedOptional) {
            viewModel.startRun()
        } else {
            askedOptional = true
            optionalLauncher.launch(missing.toTypedArray())
        }
    }

    // 설정 화면에서 권한이나 GPS 를 바꾸고 돌아올 수 있으므로 매번 다시 확인한다.
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.refreshLocationStatus()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // 서비스가 기록을 시작하면 바로 진행 화면으로 넘어간다.
    LaunchedEffect(state.tracking.isActive) {
        if (state.tracking.isActive) onRunStarted()
    }

    Scaffold(topBar = { TopAppBar(title = { Text("러닝") }) }) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            item {
                GpsStatusCard(
                    hasPermission = state.hasLocationPermission,
                    gpsEnabled = state.gpsEnabled,
                    permissionBlocked = locationBlocked,
                    onRequestPermission = { locationLauncher.launch(LOCATION_PERMISSIONS) },
                    onOpenAppSettings = {
                        context.startActivity(
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
                        )
                    },
                    onOpenLocationSettings = {
                        context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
                    },
                )
            }

            item {
                SectionLabel("러닝 모드")
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RunGoalType.entries.forEach { type ->
                        FilterChip(
                            selected = state.goalType == type,
                            onClick = { viewModel.setGoalType(type) },
                            label = { Text(type.label) },
                        )
                    }
                }
            }

            when (state.goalType) {
                RunGoalType.FREE -> item {
                    Text(
                        text = "거리와 시간 제한 없이 기록합니다.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                RunGoalType.DISTANCE -> item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        GoalStepper(
                            label = "목표 거리",
                            number = String.format(java.util.Locale.US, "%.1f", state.goalDistanceKm),
                            unit = "km",
                            onMinus = { viewModel.changeGoalDistance(-0.5) },
                            onPlus = { viewModel.changeGoalDistance(0.5) },
                        )
                        // 0.5km 씩만 움직이면 5km 에서 10.5km 까지 열한 번을 눌러야 한다. 자주 쓰는 값은 바로 고른다.
                        GoalPresets(
                            options = DISTANCE_PRESETS,
                            selected = state.goalDistanceKm,
                            onSelect = viewModel::setGoalDistance,
                        )
                    }
                }

                RunGoalType.DURATION -> item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        GoalStepper(
                            label = "목표 시간",
                            number = "${state.goalDurationMinutes}",
                            unit = "분",
                            onMinus = { viewModel.changeGoalDuration(-5) },
                            onPlus = { viewModel.changeGoalDuration(5) },
                        )
                        GoalPresets(
                            options = DURATION_PRESETS,
                            selected = state.goalDurationMinutes.toDouble(),
                            onSelect = { viewModel.setGoalDuration(it.toInt()) },
                        )
                    }
                }
            }

            item {
                Column {
                    Text(
                        text = "자동 Lap: ${state.settings.autoLapMeters}m 마다",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = when {
                            !state.stepSensorAvailable -> "걸음 수: 이 기기에는 걸음 센서가 없습니다"
                            !state.stepPermissionGranted && !askedOptional ->
                                "걸음 수: 시작할 때 신체활동 권한을 요청합니다 (거부해도 러닝 기록은 정상)"
                            !state.stepPermissionGranted ->
                                "걸음 수: 신체활동 권한이 없어 세지 않습니다 (러닝 기록은 정상)"
                            else -> "걸음 수: 기록합니다"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            item {
                HealthButton(
                    onClick = onStart,
                    enabled = state.canStart,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(72.dp),
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(28.dp))
                    Text(text = "러닝 시작", style = MaterialTheme.typography.headlineSmall)
                }
            }

            item {
                Text(
                    text = "화면이 꺼져도 기록은 계속됩니다.",
                    style = MaterialTheme.typography.bodySmall,
                    // outline 은 흰 바탕에서 2.8:1 이라 작은 글씨 기준(4.5:1)에 못 미친다.
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** 시작 전 점검 띠. 준비되면 라임, 막혀 있으면 오류색 면으로 알린다(글자도 함께 바뀐다). */
@Composable
internal fun GpsStatusCard(
    hasPermission: Boolean,
    gpsEnabled: Boolean,
    permissionBlocked: Boolean,
    onRequestPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onOpenLocationSettings: () -> Unit,
) {
    val ready = hasPermission && gpsEnabled
    val container = if (ready) MaterialTheme.healthColors.accent else MaterialTheme.colorScheme.errorContainer
    val content = if (ready) MaterialTheme.healthColors.onAccent else MaterialTheme.colorScheme.onErrorContainer
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .background(container)
            .padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = if (ready) Icons.Filled.GpsFixed else Icons.Filled.GpsOff,
                contentDescription = null,
                tint = content,
            )
            Text(
                text = when {
                    !hasPermission -> "위치 권한이 필요합니다"
                    !gpsEnabled -> "위치(GPS)가 꺼져 있습니다"
                    else -> "GPS 준비됨"
                },
                style = MaterialTheme.typography.titleMedium,
                color = content,
                modifier = Modifier.padding(start = 8.dp),
            )
        }

        if (!hasPermission) {
            Text(
                text = "러닝 경로를 기록하려면 위치 권한을 허용해 주세요.",
                style = MaterialTheme.typography.bodySmall,
                color = content,
                modifier = Modifier.padding(top = 4.dp),
            )
            if (permissionBlocked) {
                // 더는 허용 창이 뜨지 않는다. 같은 버튼을 또 누르게 두면 아무 일도 안 일어나 막힌 줄 모른다.
                Text(
                    text = "허용 창이 더 뜨지 않습니다. 앱 설정의 권한에서 위치를 허용해 주세요.",
                    style = MaterialTheme.typography.bodySmall,
                    color = content,
                    modifier = Modifier.padding(top = 4.dp),
                )
                HealthOutlinedButton(
                    onClick = onOpenAppSettings,
                    compact = true,
                    modifier = Modifier.padding(top = 12.dp),
                ) { Text("앱 설정 열기", color = content) }
            } else {
                HealthOutlinedButton(
                    onClick = onRequestPermission,
                    compact = true,
                    modifier = Modifier.padding(top = 12.dp),
                ) { Text("권한 허용하기", color = content) }
            }
        } else if (!gpsEnabled) {
            Text(
                text = "설정에서 위치를 켜 주세요.",
                style = MaterialTheme.typography.bodySmall,
                color = content,
                modifier = Modifier.padding(top = 4.dp),
            )
            HealthOutlinedButton(
                onClick = onOpenLocationSettings,
                compact = true,
                modifier = Modifier.padding(top = 12.dp),
            ) { Text("위치 설정 열기", color = content) }
        }
    }
}

@Composable
private fun GoalStepper(
    label: String,
    number: String,
    unit: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge)
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onMinus) { Icon(Icons.Filled.Remove, contentDescription = "줄이기") }
            MetricValue(number = number, unit = unit, modifier = Modifier.padding(horizontal = 4.dp))
            IconButton(onClick = onPlus) { Icon(Icons.Filled.Add, contentDescription = "늘리기") }
        }
    }
}

/** 자주 쓰는 목표를 한 번에 고르는 칩. 값이 같으면 선택된 것으로 칠한다. */
@Composable
private fun GoalPresets(
    options: List<Pair<Double, String>>,
    selected: Double,
    onSelect: (Double) -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (value, label) ->
            FilterChip(
                selected = kotlin.math.abs(value - selected) < 0.01,
                onClick = { onSelect(value) },
                label = { Text(label) },
            )
        }
    }
}

private fun Context.findActivity(): Activity? {
    var current: Context? = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}

private val LOCATION_PERMISSIONS = arrayOf(
    Manifest.permission.ACCESS_FINE_LOCATION,
    Manifest.permission.ACCESS_COARSE_LOCATION,
)

private val DISTANCE_PRESETS = listOf(3.0 to "3km", 5.0 to "5km", 10.0 to "10km", 21.1 to "하프")
private val DURATION_PRESETS = listOf(20.0 to "20분", 30.0 to "30분", 45.0 to "45분", 60.0 to "60분")
