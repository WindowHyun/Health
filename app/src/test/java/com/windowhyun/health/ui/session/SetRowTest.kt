package com.windowhyun.health.ui.session

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.google.common.truth.Truth.assertThat
import com.windowhyun.health.core.designsystem.theme.HealthTheme
import com.windowhyun.health.core.model.ExerciseTrackingType
import com.windowhyun.health.core.model.SetType
import com.windowhyun.health.core.model.WeightUnit
import com.windowhyun.health.domain.model.WorkoutSet
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 세트 한 줄: 번호 메뉴(종류 바꾸기 · 삭제), 값이 비었을 때의 완료 버튼, 지난번 값 안내.
 *
 * 가장 좁은 폰 폭(360dp)에서 그린다. 숫자칸이 좁아지는 폭이라서 그때도 조작이 되는지 같이 본다.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h800dp-xxhdpi")
class SetRowTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun set(
        number: Int = 1,
        weightKg: Double = 60.0,
        reps: Int = 8,
        type: SetType = SetType.NORMAL,
        completed: Boolean = false,
    ) = WorkoutSet(id = number.toLong(), setNumber = number, weightKg = weightKg, reps = reps, completed = completed, setType = type)

    private fun show(
        set: WorkoutSet,
        trackingType: ExerciseTrackingType = ExerciseTrackingType.WEIGHT_REPS,
        previous: WorkoutSet? = null,
        onSetTypeChange: ((SetType) -> Unit)? = null,
        onToggleCompleted: () -> Unit = {},
        onRemove: () -> Unit = {},
    ) {
        compose.setContent {
            HealthTheme {
                SetRow(
                    set = set,
                    weightUnit = WeightUnit.KG,
                    trackingType = trackingType,
                    onValuesChange = { _, _, _ -> },
                    onToggleCompleted = { _, _, _ -> onToggleCompleted() },
                    onRemove = onRemove,
                    onSetTypeChange = onSetTypeChange,
                    previousSet = previous,
                )
            }
        }
    }

    private fun openMenu(number: Int = 1, typeLabel: String = "본세트") {
        compose.onNodeWithContentDescription("${number}번 세트, $typeLabel. 누르면 메뉴가 열립니다").performClick()
    }

    // ----- 세트 번호 메뉴 -----

    @Test
    fun `picking a type from the number menu reports that type`() {
        val picked = mutableListOf<SetType>()
        show(set(number = 2), onSetTypeChange = { picked += it })

        openMenu(number = 2)
        compose.onNodeWithText("워밍업").performClick()

        assertThat(picked).containsExactly(SetType.WARMUP)
    }

    @Test
    fun `the menu offers every type and tells that a warmup is left out of the totals`() {
        show(set(), onSetTypeChange = {})

        openMenu()

        compose.onNodeWithText("본세트").assertIsDisplayed()
        compose.onNodeWithText("워밍업").assertIsDisplayed()
        compose.onNodeWithText("드롭세트").assertIsDisplayed()
        compose.onNodeWithText("실패세트").assertIsDisplayed()
        compose.onNodeWithText("볼륨·기록 집계에서 제외").assertIsDisplayed()
        compose.onNodeWithText("세트 삭제").assertIsDisplayed()
    }

    @Test
    fun `the menu marks the type the set already has`() {
        show(set(type = SetType.DROP), onSetTypeChange = {})

        openMenu(typeLabel = "드롭세트")

        compose.onNodeWithContentDescription("선택됨", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun `choosing the type the set already has changes nothing`() {
        val picked = mutableListOf<SetType>()
        show(set(type = SetType.WARMUP), onSetTypeChange = { picked += it })

        openMenu(typeLabel = "워밍업")
        compose.onNodeWithText("워밍업").performClick()

        assertThat(picked).isEmpty()
    }

    @Test
    fun `a row that cannot change its type still offers delete`() {
        var removed = 0
        show(set(), onSetTypeChange = null, onRemove = { removed++ })

        openMenu()
        compose.onNodeWithText("세트 삭제").performClick()

        assertThat(removed).isEqualTo(1)
    }

    // ----- 완료 버튼 -----

    @Test
    fun `completing a set that has reps reports it`() {
        var completed = 0
        show(set(reps = 8), onToggleCompleted = { completed++ })

        compose.onNodeWithContentDescription("세트 완료").performClick()

        assertThat(completed).isEqualTo(1)
    }

    @Test
    fun `completing with no reps moves to the reps field instead of doing nothing`() {
        var completed = 0
        show(set(weightKg = 60.0, reps = 0), onToggleCompleted = { completed++ })

        compose.onNodeWithContentDescription("세트 완료").performClick()

        assertThat(completed).isEqualTo(0)
        compose.onNodeWithContentDescription("1세트 횟수").assertIsFocused()
    }

    @Test
    fun `completing a timed set with no time moves to the minutes field`() {
        var completed = 0
        show(
            WorkoutSet(id = 1, setNumber = 1, weightKg = 0.0, reps = 0, completed = false),
            trackingType = ExerciseTrackingType.TIME,
            onToggleCompleted = { completed++ },
        )

        compose.onNodeWithContentDescription("세트 완료").performClick()

        assertThat(completed).isEqualTo(0)
        compose.onNodeWithContentDescription("1세트 시간(분)").assertIsFocused()
    }

    @Test
    fun `a finished set can be taken back even though its fields are filled`() {
        var toggled = 0
        show(set(completed = true), onToggleCompleted = { toggled++ })

        compose.onNodeWithContentDescription("세트 완료 취소").performClick()

        assertThat(toggled).isEqualTo(1)
    }

    // ----- 지난번 값 안내 -----

    @Test
    fun `an empty field tells what the same set was last time`() {
        show(
            set(weightKg = 0.0, reps = 0),
            previous = set(weightKg = 80.0, reps = 8),
        )

        compose.onNodeWithContentDescription("1세트 중량, 지난번 80kg").assertIsDisplayed()
        compose.onNodeWithContentDescription("1세트 횟수, 지난번 8회").assertIsDisplayed()
    }

    @Test
    fun `a field that already has a value does not repeat last time`() {
        show(
            set(weightKg = 70.0, reps = 5),
            previous = set(weightKg = 80.0, reps = 8),
        )

        compose.onNodeWithContentDescription("1세트 중량").assertIsDisplayed()
        compose.onNodeWithContentDescription("1세트 횟수").assertIsDisplayed()
    }
}
