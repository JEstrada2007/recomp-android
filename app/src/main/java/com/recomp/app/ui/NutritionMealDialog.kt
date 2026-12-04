package com.recomp.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.recomp.app.data.MealEntry
import com.recomp.app.nutrition.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.Locale

@Composable
fun NutritionMealDialog(existing: MealEntry?, date: String, favorites: Set<Long>, onToggleFavorite: (Long) -> Unit, onDismiss: () -> Unit, onSave: (MealEntry) -> Unit) {
    val context = LocalContext.current
    var catalog by remember { mutableStateOf<List<Food>>(emptyList()) }
    var catalogReady by remember { mutableStateOf(false) }
    var catalogError by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        try {
            catalog = withContext(Dispatchers.IO) {
                context.assets.open("usda_foods.tsv").bufferedReader().use { FoodCatalog.parse(it.lineSequence()) }
            }
        } catch (_: IOException) {
            catalogError = true
        } catch (_: IllegalArgumentException) {
            catalogError = true
        }
        catalogReady = true
    }
    var useCatalog by remember { mutableStateOf(existing == null) }
    var favoritesOnly by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf<Food?>(null) }
    var grams by remember { mutableStateOf("100") }
    var name by remember { mutableStateOf(existing?.name.orEmpty()) }
    var kcal by remember { mutableStateOf(existing?.calories?.toString().orEmpty()) }
    var protein by remember { mutableStateOf(existing?.proteinGrams?.toString().orEmpty()) }
    var carbs by remember { mutableStateOf(existing?.carbohydrateGrams?.toString().orEmpty()) }
    var fat by remember { mutableStateOf(existing?.fatGrams?.toString().orEmpty()) }
    var fiber by remember { mutableStateOf(existing?.fiberGrams?.toString().orEmpty()) }
    fun number(s: String) = s.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0 }
    val amount = number(grams)?.takeIf { it > 0 && it <= 10000 }
    val portion = if (amount != null) selected?.per100g?.portion(amount) else null
    val manualKcal = number(kcal)?.takeIf { it <= 100000 }
    val manualProtein = number(protein)?.takeIf { it <= 10000 }
    val optionalValid = listOf(carbs, fat, fiber).all { it.isBlank() || (number(it)?.let { n -> n <= 10000 } == true) }
    val manualValid = name.isNotBlank() && manualKcal != null && manualProtein != null && optionalValid
    var matches by remember { mutableStateOf<List<Food>>(emptyList()) }
    LaunchedEffect(catalog, query, favoritesOnly, favorites) {
        matches = withContext(Dispatchers.Default) {
            val source = if (favoritesOnly) catalog.filter { it.fdcId in favorites } else catalog
            if (query.isBlank() && favoritesOnly) source.take(20) else FoodCatalog.search(source, query, if (favoritesOnly) 20 else 12)
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Registrar alimento" else "Editar alimento") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = useCatalog, onClick = { useCatalog = true }, label = { Text("USDA offline") })
                    FilterChip(selected = !useCatalog, onClick = { useCatalog = false }, label = { Text("Manual") })
                }
                if (useCatalog) {
                    if (!catalogReady) Text("Cargando catálogo local…")
                    else if (catalogError || catalog.isEmpty()) Text("Catálogo no incluido en esta compilación. Usa el registro manual.")
                    else {
                        FilterChip(selected = favoritesOnly, onClick = { favoritesOnly = !favoritesOnly; selected = null; query = "" },
                            label = { Text("Favoritos (" + favorites.size + ")") })
                        OutlinedTextField(query, { query = it; selected = null }, label = { Text("Buscar: arroz, huevo, pollo…") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        if (selected == null) matches.forEach { food ->
                            TextButton(onClick = { selected = food; query = food.name }) { Text(food.name) }
                        }
                        if (selected == null && (query.isNotBlank() || favoritesOnly) && matches.isEmpty()) Text("Sin resultados")
                        selected?.let { food ->
                            Text(food.name)
                            Text("USDA FoodData Central · FDC " + food.fdcId)
                            OutlinedButton(onClick = { onToggleFavorite(food.fdcId) }) {
                                Text(if (food.fdcId in favorites) "Quitar de favoritos" else "Añadir a favoritos")
                            }
                            NutritionField("Cantidad (g)", grams) { grams = it }
                            portion?.let { p ->
                                Text(p.roundedCalories().toString() + " kcal · P " + fmt(p.protein) +
                                    " · C " + fmt(p.carbs) + " · G " + fmt(p.fat) + " · Fibra " + fmt(p.fiber) + " g")
                            }
                        }
                    }
                } else {
                    NutritionField("Nombre", name) { name = it }
                    NutritionField("Calorías (kcal)", kcal) { kcal = it }
                    NutritionField("Proteínas (g)", protein) { protein = it }
                    NutritionField("Carbohidratos (g)", carbs) { carbs = it }
                    NutritionField("Grasas (g)", fat) { fat = it }
                    NutritionField("Fibra (g)", fiber) { fiber = it }
                    Text("Deja los nutrientes desconocidos en blanco; cero significa que conoces su valor.")
                    if (existing?.foodFdcId != null) Text("Al editar manualmente se elimina la referencia USDA del registro.")
                }
            }
        },
        confirmButton = {
            TextButton(enabled = if (useCatalog) portion != null else manualValid, onClick = {
                val id = existing?.id ?: 0L
                val day = existing?.date ?: date
                if (useCatalog) {
                    val food = selected ?: return@TextButton
                    val p = portion ?: return@TextButton
                    onSave(MealEntry(id, day, food.name, p.roundedCalories(), p.protein, p.carbs, p.fat, p.fiber, food.fdcId, amount))
                } else if (manualValid) {
                    onSave(MealEntry(id, day, name.trim(), Nutrients(manualKcal!!, manualProtein!!, number(carbs), number(fat), number(fiber)).roundedCalories(),
                        manualProtein, number(carbs), number(fat), number(fiber)))
                }
            }) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@Composable
private fun NutritionField(label: String, value: String, change: (String) -> Unit) {
    OutlinedTextField(value, change, label = { Text(label) }, singleLine = true, modifier = Modifier.fillMaxWidth())
}
private fun fmt(n: Double?): String = n?.let { String.format(Locale.US, "%.1f", it) } ?: "—"
