package com.recomp.app.nutrition

import org.junit.Assert.*
import org.junit.Test

class NutritionGoalsTest {
    @Test fun blankAndInvalidGoal() {
        for (text in listOf("", "-1", "0", "NaN", "Infinity", "10001")) assertNull(parseGoal(text, 10000.0))
        assertEquals(12.5, parseGoal(" 12,5 ", 10000.0)!!, 0.0)
    }
    @Test fun remainingAndProgress() {
        val p = goalProgress(KnownTotal(75.0, 0), 100.0)
        assertEquals(0.75f, p.fraction, 0f)
        assertEquals(25.0, p.remaining!!, 0.0)
        assertFalse(p.incomplete)
    }
    @Test fun incompleteHasNoFalseRemaining() {
        val p = goalProgress(KnownTotal(30.0, 2), 100.0)
        assertNull(p.remaining)
        assertTrue(p.incomplete)
    }
    @Test fun exceedingGoalDoesNotOverflow() {
        val p = goalProgress(KnownTotal(150.0, 0), 100.0)
        assertEquals(1f, p.fraction, 0f)
        assertEquals(0.0, p.remaining!!, 0.0)
    }
    @Test fun defaultGoalsUnset() {
        assertNull(NutritionGoals().protein)
        assertTrue(runCatching { NutritionGoals(fat = Double.NaN) }.isFailure)
        assertTrue(runCatching { NutritionGoals(kcal = 0.0) }.isFailure)
    }
}
