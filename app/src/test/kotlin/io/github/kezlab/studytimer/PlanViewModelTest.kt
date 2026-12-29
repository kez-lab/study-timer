package io.github.kezlab.studytimer

import org.junit.Assert.*
import org.junit.Test

class PlanViewModelTest {
    @Test
    fun goalValidationCatchesShortForbiddenAndLongInputs() {
        assertNull(validatePlanGoal(""))
        assertNotNull(validatePlanGoal("짧음"))
        assertNotNull(validatePlanGoal("Compose!@#"))
        assertNotNull(validatePlanGoal("가".repeat(31)))
        assertNull(validatePlanGoal("Compose 리컴포지션 정리"))
    }

    @Test
    fun addingValidGoalPrependsItemAndTogglesCompletion() {
        val vm = PlanViewModel { 1_000L }
        val initialSize = vm.uiState.value.plans.size

        vm.onGoalQueryChange("성능 실험 목표 추가")
        vm.addOrValidateGoal(targetMinutes = 25)

        val afterAdd = vm.uiState.value
        assertEquals("", afterAdd.goalQuery)
        assertEquals(initialSize + 1, afterAdd.plans.size)
        val created = afterAdd.plans.first()
        assertEquals("성능 실험 목표 추가", created.title)
        assertFalse(created.completed)

        vm.togglePlanCompleted(created.id)
        val toggled = vm.uiState.value.plans.first { it.id == created.id }
        assertTrue(toggled.completed)
        assertEquals(PlanCategory.DONE, toggled.category)
    }
}
