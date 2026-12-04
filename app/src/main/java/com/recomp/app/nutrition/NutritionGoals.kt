package com.recomp.app.nutrition

/** Optional user-defined daily goals, not medical recommendations. */
data class NutritionGoals(
    val kcal: Double? = null,
    val protein: Double? = null,
    val carbs: Double? = null,
    val fat: Double? = null,
    val fiber: Double? = null
) {
    init {
        require(kcal == null || (kcal.isFinite() && kcal > 0 && kcal <= 100000))
        require(listOfNotNull(protein, carbs, fat, fiber).all { it.isFinite() && it > 0 && it <= 10000 })
    }
}

fun parseGoal(input: String, maximum: Double): Double? =
    input.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() && it > 0 && it <= maximum }

data class GoalProgress(val fraction: Float, val remaining: Double?, val incomplete: Boolean)
fun goalProgress(total: KnownTotal, target: Double): GoalProgress {
    require(target.isFinite() && target > 0 && total.grams.isFinite() && total.grams >= 0 && total.missing >= 0)
    return GoalProgress((total.grams / target).coerceIn(0.0, 1.0).toFloat(),
        if (total.missing == 0) (target - total.grams).coerceAtLeast(0.0) else null,
        total.missing > 0)
}
