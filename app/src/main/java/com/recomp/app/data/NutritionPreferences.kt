package com.recomp.app.data

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import com.recomp.app.nutrition.NutritionGoals
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.nutritionStore by preferencesDataStore("nutrition")

class NutritionPreferences(private val context: Context) {
    private object Keys {
        val KCAL = doublePreferencesKey("kcal")
        val PROTEIN = doublePreferencesKey("protein")
        val CARBS = doublePreferencesKey("carbs")
        val FAT = doublePreferencesKey("fat")
        val FIBER = doublePreferencesKey("fiber")
        val FAVORITES = stringSetPreferencesKey("favorite_fdc_ids")
    }
    val goals: Flow<NutritionGoals> = context.nutritionStore.data.map { p ->
        NutritionGoals(p[Keys.KCAL], p[Keys.PROTEIN], p[Keys.CARBS], p[Keys.FAT], p[Keys.FIBER])
    }
    val favorites: Flow<Set<Long>> = context.nutritionStore.data.map { p ->
        p[Keys.FAVORITES].orEmpty().mapNotNull { it.toLongOrNull()?.takeIf { id -> id > 0 } }.toSet()
    }
    suspend fun saveGoals(goals: NutritionGoals) {
        context.nutritionStore.edit { p ->
            fun set(key: Preferences.Key<Double>, value: Double?) {
                if (value == null) p.remove(key) else p[key] = value
            }
            set(Keys.KCAL, goals.kcal); set(Keys.PROTEIN, goals.protein)
            set(Keys.CARBS, goals.carbs); set(Keys.FAT, goals.fat); set(Keys.FIBER, goals.fiber)
        }
    }
    suspend fun toggleFavorite(id: Long) {
        require(id > 0)
        context.nutritionStore.edit { p ->
            val ids = p[Keys.FAVORITES].orEmpty().toMutableSet()
            val key = id.toString()
            if (!ids.add(key)) ids.remove(key)
            p[Keys.FAVORITES] = ids
        }
    }
}
