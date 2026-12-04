package com.recomp.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.recomp.app.nutrition.NutritionGoals
import com.recomp.app.nutrition.parseGoal

@Composable
fun NutritionGoalsDialog(goals: NutritionGoals, onDismiss: () -> Unit, onSave: (NutritionGoals) -> Unit) {
    var kcal by remember { mutableStateOf(goals.kcal?.toString().orEmpty()) }
    var protein by remember { mutableStateOf(goals.protein?.toString().orEmpty()) }
    var carbs by remember { mutableStateOf(goals.carbs?.toString().orEmpty()) }
    var fat by remember { mutableStateOf(goals.fat?.toString().orEmpty()) }
    var fiber by remember { mutableStateOf(goals.fiber?.toString().orEmpty()) }
    val valid = (kcal.isBlank() || parseGoal(kcal, 100000.0) != null) &&
        listOf(protein, carbs, fat, fiber).all { it.isBlank() || parseGoal(it, 10000.0) != null }
    AlertDialog(onDismissRequest = onDismiss,
        title = { Text("Metas nutricionales") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Metas opcionales definidas por ti. Deja un campo vacío para quitar su meta; las calorías volverán al cálculo orientativo del perfil.")
                GoalField("Calorías (kcal)", kcal) { kcal = it }
                GoalField("Proteínas (g)", protein) { protein = it }
                GoalField("Carbohidratos (g)", carbs) { carbs = it }
                GoalField("Grasas (g)", fat) { fat = it }
                GoalField("Fibra (g)", fiber) { fiber = it }
                if (!valid) Text("Usa cantidades positivas y finitas.", color = MaterialTheme.colorScheme.error)
                Text("Son referencias de seguimiento, no una prescripción nutricional.")
            }
        },
        confirmButton = {
            TextButton(enabled = valid, onClick = {
                onSave(NutritionGoals(parseGoal(kcal, 100000.0), parseGoal(protein, 10000.0),
                    parseGoal(carbs, 10000.0), parseGoal(fat, 10000.0), parseGoal(fiber, 10000.0)))
            }) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@Composable
private fun GoalField(label: String, value: String, onChange: (String) -> Unit) {
    OutlinedTextField(value, onChange, label = { Text(label) }, singleLine = true, modifier = Modifier.fillMaxWidth())
}
