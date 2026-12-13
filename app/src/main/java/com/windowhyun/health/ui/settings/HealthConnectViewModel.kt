package com.windowhyun.health.ui.settings

import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.WeightRecord
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.windowhyun.health.data.healthconnect.HealthConnectSync
import com.windowhyun.health.domain.model.HealthConnectStatus
import com.windowhyun.health.domain.repository.HealthConnectRepository
import com.windowhyun.health.domain.repository.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale
import javax.inject.Inject

data class HealthConnectUiState(
    val status: HealthConnectStatus = HealthConnectStatus.UNSUPPORTED,
    /** 운동 · 러닝을 내보낼 권한. */
    val writeGranted: Boolean = false,
    val heartRateGranted: Boolean = false,
    val weightGranted: Boolean = false,
    /** 설정에서 켠 자동 보내기. 쓰기 권한이 없으면 켜 있어도 보내지 못한다. */
    val autoSync: Boolean = false,
    val working: Boolean = false,
    val message: String? = null,
    val error: String? = null,
) {
    /** 요청한 권한을 모두 받았는가. */
    val allGranted: Boolean get() = writeGranted && heartRateGranted && weightGranted
}

/**
 * 설정 화면의 "건강 연결(Health Connect)" 구역.
 *
 * 권한은 안드로이드 화면(Health Connect 의 권한 창)에서 받는다. 이 클래스는 그 결과를 읽어 상태를
 * 보여 주고, 켠 사람에게만 자동 보내기 · 지난 기록 보내기 · 체중 가져오기를 실행한다.
 */
@HiltViewModel
class HealthConnectViewModel @Inject constructor(
    private val healthConnect: HealthConnectRepository,
    private val sync: HealthConnectSync,
    private val settingsRepository: SettingsRepository,
) : ViewModel() {

    /** 권한 창에 넘길 권한 목록. */
    val permissions: Set<String> get() = healthConnect.permissions

    private val local = MutableStateFlow(HealthConnectUiState())

    val uiState: StateFlow<HealthConnectUiState> = combine(
        local,
        settingsRepository.settings,
    ) { state, settings ->
        state.copy(autoSync = settings.healthConnectAutoSync)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HealthConnectUiState())

    init {
        refresh()
    }

    /** Health Connect 의 현재 상태와 권한을 다시 읽는다. 화면이 다시 보일 때마다 부른다. */
    fun refresh() {
        viewModelScope.launch { refreshNow() }
    }

    /**
     * 권한 창이 닫혔다. [enableAutoSync] 는 "켜기"를 눌러서 창을 연 경우로, 쓰기 권한을 받았으면 켠다.
     * 거부했으면 켜지 않고 이유를 알려 준다.
     */
    fun onPermissionResult(enableAutoSync: Boolean) {
        viewModelScope.launch {
            refreshNow()
            if (!enableAutoSync) return@launch
            if (local.value.writeGranted) {
                settingsRepository.update { it.copy(healthConnectAutoSync = true) }
                local.update { it.copy(message = "이제 끝낸 운동과 러닝을 Health Connect 로 보냅니다.", error = null) }
            } else {
                local.update {
                    it.copy(message = null, error = "운동 기록을 쓰는 권한을 허용해야 보낼 수 있습니다.")
                }
            }
        }
    }

    fun disableAutoSync() {
        viewModelScope.launch { settingsRepository.update { it.copy(healthConnectAutoSync = false) } }
    }

    /** 최근 90일의 끝난 기록을 모두 보낸다. 이미 보낸 기록은 덮어써서 중복되지 않는다. */
    fun sendPastRecords() {
        if (local.value.working) return
        viewModelScope.launch {
            local.update { it.copy(working = true, message = null, error = null) }
            val result = sync.backfill(days = BACKFILL_DAYS)
            local.update {
                when {
                    result.total == 0 -> it.copy(working = false, message = "보낼 기록이 없습니다.")
                    result.sent == 0 -> it.copy(working = false, error = "기록을 보내지 못했습니다. 권한과 Health Connect 상태를 확인해 주세요.")
                    else -> it.copy(
                        working = false,
                        message = "${result.sent}개를 보냈습니다." +
                            if (result.sent < result.total) " (${result.total - result.sent}개는 보내지 못했습니다.)" else "",
                    )
                }
            }
        }
    }

    /** Health Connect 의 가장 최근 체중을 칼로리 계산용 체중으로 가져온다. */
    fun importWeight() {
        if (local.value.working) return
        viewModelScope.launch {
            local.update { it.copy(working = true, message = null, error = null) }
            val weight = healthConnect.latestWeightKg()
            if (weight == null) {
                local.update {
                    it.copy(working = false, error = "가져올 체중 기록이 없습니다. Health Connect 에 체중이 있는지, 체중 읽기를 허용했는지 확인해 주세요.")
                }
                return@launch
            }
            val kg = weight.coerceIn(MIN_WEIGHT_KG, MAX_WEIGHT_KG)
            settingsRepository.update { it.copy(bodyWeightKg = kg) }
            local.update {
                it.copy(working = false, message = String.format(Locale.US, "체중 %.1fkg 를 가져왔습니다.", kg))
            }
        }
    }

    private suspend fun refreshNow() {
        val status = healthConnect.status()
        val granted = healthConnect.grantedPermissions()
        local.update {
            it.copy(
                status = status,
                writeGranted = granted.contains(HealthPermission.getWritePermission(ExerciseSessionRecord::class)),
                heartRateGranted = granted.contains(HealthPermission.getReadPermission(HeartRateRecord::class)),
                weightGranted = granted.contains(HealthPermission.getReadPermission(WeightRecord::class)),
            )
        }
    }

    private companion object {
        const val BACKFILL_DAYS = 90
        const val MIN_WEIGHT_KG = 20.0
        const val MAX_WEIGHT_KG = 250.0
    }
}
