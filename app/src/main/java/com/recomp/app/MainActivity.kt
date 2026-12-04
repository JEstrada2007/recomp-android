package com.recomp.app

import android.os.Bundle
import android.os.SystemClock
import androidx.compose.runtime.saveable.rememberSaveable
import java.io.File
import com.recomp.app.update.AvailableUpdate
import com.recomp.app.update.UpdateManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.recomp.app.data.*
import com.recomp.app.nutrition.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.recomp.app.ui.*
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

private val NavLabels = listOf("Inicio", "Comidas", "Actividad", "Progreso", "Ajustes")
private val Routine = listOf(
    "Sentadillas a una silla" to "2 × 8–12",
    "Flexiones en pared o mesa" to "2 × 8–12",
    "Remo con mochila" to "2 × 10–12",
    "Puente de glúteos" to "2 × 12–15",
    "Press de hombros" to "2 × 8–12",
    "Plancha apoyada" to "2 × 15–30 s"
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val dao = RecompDatabase.get(applicationContext).dao()
        val store = ProfileStore(applicationContext)
        val nutritionPrefs = NutritionPreferences(applicationContext)
        setContent {
            RecompTheme {
                val weights by dao.observeWeights().collectAsState(initial = emptyList())
                val meals by dao.observeMeals().collectAsState(initial = emptyList())
                val workouts by dao.observeWorkouts().collectAsState(initial = emptyList())
                val stepDays by dao.observeStepDays().collectAsState(initial = emptyList())
                val cardioSessions by dao.observeCardioSessions().collectAsState(initial = emptyList())
                val sensorState = rememberStepSensor(dao)
                val profile by store.profile.collectAsState(initial = UserProfile())
                val goals by nutritionPrefs.goals.collectAsState(initial = NutritionGoals())
                val favorites by nutritionPrefs.favorites.collectAsState(initial = emptySet())
                var goalsDialog by remember { mutableStateOf(false) }
                val scope = rememberCoroutineScope()
                var tab by remember { mutableStateOf(0) }
                val today = LocalDate.now().toString()
                val todayMeals = remember(meals, today) { meals.filter { it.date == today } }
                val todaysCalories = todayMeals.sumOf { it.calories }
                val todaysProtein = todayMeals.sumOf { it.proteinGrams }
                val currentWeight = weights.firstOrNull()?.weightKg ?: profile.initialWeightKg
                val latestWaist = weights.firstOrNull { it.waistCm != null }?.waistCm
                var weightDialog by remember { mutableStateOf(false) }
                var mealDialog by remember { mutableStateOf(false) }
                var editingMeal by remember { mutableStateOf<MealEntry?>(null) }
                var workoutDialog by remember { mutableStateOf(false) }
                var cardioStartedAt by rememberSaveable { mutableLongStateOf(0L) }
                var cardioMode by rememberSaveable { mutableStateOf("") }
                val todayStepDay = stepDays.firstOrNull { it.date == today }
                var availableUpdate by remember { mutableStateOf<AvailableUpdate?>(null) }
                var updateDialog by remember { mutableStateOf(false) }
                var updateBusy by remember { mutableStateOf(false) }
                var updateMessage by remember { mutableStateOf("") }
                var updateProgress by remember { mutableIntStateOf(0) }
                var downloadedApk by remember { mutableStateOf<File?>(null) }

                val checkUpdates: (Boolean) -> Unit = { interactive ->
                    scope.launch {
                        if (BuildConfig.DEBUG) {
                            if (interactive) updateMessage = "Esta compilación de desarrollo no se puede actualizar en sitio. Instala una versión firmada desde Releases."
                        } else {
                            updateBusy = true
                            try {
                                val candidate = UpdateManager.check()
                                availableUpdate = candidate
                                if (candidate != null) {
                                    updateDialog = true
                                } else if (interactive) {
                                    updateMessage = "Ya tienes la versión más reciente."
                                }
                            } catch (e: Exception) {
                                if (interactive) updateMessage = "No se pudo comprobar la versión: " + (e.message ?: "Error de red")
                            } finally {
                                updateBusy = false
                            }
                        }
                    }
                }
                LaunchedEffect(Unit) { checkUpdates(false) }

                val installDownloaded: () -> Unit = {
                    downloadedApk?.let { apk ->
                        runCatching { UpdateManager.install(this@MainActivity, apk) }
                            .onSuccess { started ->
                                if (!started) updateMessage = "Autoriza instalar apps desde Recomp y pulsa Instalar APK descargado."
                            }
                            .onFailure { updateMessage = "No se pudo abrir el instalador: " + (it.message ?: "Error") }
                    }
                }

                var exportSnapshot by remember { mutableStateOf("") }
                val exporter = rememberLauncherForActivityResult(
                    ActivityResultContracts.CreateDocument("application/json")
                ) { uri ->
                    if (uri != null) {
                        runCatching {
                            contentResolver.openOutputStream(uri)?.use { output ->
                                output.write(exportSnapshot.toByteArray(Charsets.UTF_8))
                            } ?: error("No se pudo abrir el archivo")
                        }
                    }
                }

                Scaffold(
                    containerColor = Background,
                    bottomBar = {
                        if (profile.isConfigured) NavigationBar(containerColor = Color(0xFF1C142E)) {
                            NavLabels.forEachIndexed { index, label ->
                                NavigationBarItem(
                                    selected = tab == index,
                                    onClick = { tab = index },
                                    icon = {
                                        Icon(
                                            imageVector = when (index) {
                                                0 -> Icons.Default.Home
                                                1 -> Icons.Default.Restaurant
                                                2 -> Icons.Default.DirectionsRun
                                                3 -> Icons.Default.ShowChart
                                                else -> Icons.Default.Settings
                                            },
                                            contentDescription = label
                                        )
                                    },
                                    label = { Text(label, fontSize = 9.sp, maxLines = 1) },
                                    alwaysShowLabel = true
                                )
                            }
                        }
                    }
                ) { padding ->
                    Column(
                        Modifier.fillMaxSize().padding(padding)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 18.dp, vertical = 18.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("recomp.", color = Purple, fontWeight = FontWeight.Black, fontSize = 26.sp)
                                Text("Tu progreso, a tu ritmo", color = TextMuted, fontSize = 12.sp)
                            }
                            Surface(color = Secondary, shape = RoundedCornerShape(16.dp)) {
                                Text("v" + BuildConfig.VERSION_NAME, modifier = Modifier.padding(10.dp), color = Color.White, fontSize = 12.sp)
                            }
                        }
                        if (!profile.isConfigured) {
                            SettingsScreen(
                                profile,
                                onSave = { updated -> scope.launch { store.update(updated) } },
                                onExport = {},
                                isFirstLaunch = true
                            )
                        } else when (tab) {
                            0 -> HomeScreen(
                                profile, currentWeight, latestWaist,
                                todaysCalories, todaysProtein, workouts,
                                stepsToday = (todayStepDay?.sensorSteps ?: 0) + (todayStepDay?.manualSteps ?: 0),
                                cardioToday = cardioSessions.count { it.date == today },
                                onWeight = { weightDialog = true },
                                onMeal = { mealDialog = true },
                                onWorkout = { workoutDialog = true }
                            )
                            1 -> FoodScreen(todayMeals, profile.kcalTarget, todaysCalories, todaysProtein, goals,
                                onGoals = { goalsDialog = true },
                                onDuplicate = { item -> scope.launch { dao.insertMeal(item.copy(id = 0, date = today)) } },
                                onAdd = { mealDialog = true },
                                onDelete = { item -> scope.launch { dao.deleteMeal(item) } },
                                onEdit = { item -> editingMeal = item; mealDialog = true })
                            2 -> {
                                ActivityTrackingScreen(
                                    todaySteps = todayStepDay,
                                    sessions = cardioSessions,
                                    sensorState = sensorState,
                                    activeMode = cardioMode,
                                    startedAt = cardioStartedAt,
                                    onStart = { mode ->
                                        cardioMode = mode
                                        cardioStartedAt = SystemClock.elapsedRealtime()
                                    },
                                    onCancel = {
                                        cardioMode = ""
                                        cardioStartedAt = 0L
                                    },
                                    onSave = { mode, duration, distance, notes ->
                                        scope.launch {
                                            dao.insertCardioSession(CardioSession(
                                                date = LocalDate.now().toString(),
                                                activity = mode, durationSeconds = duration,
                                                distanceKm = distance, notes = notes
                                            ))
                                        }
                                        cardioMode = ""
                                        cardioStartedAt = 0L
                                    },
                                    onDelete = { item ->
                                        scope.launch { dao.deleteCardioSession(item) }
                                    },
                                    onSetManualSteps = { amount ->
                                        scope.launch {
                                            dao.setManualSteps(LocalDate.now().toString(), amount)
                                        }
                                    }
                                )
                                TrainingScreen(workouts, today,
                                    onAdd = { workoutDialog = true },
                                    onDelete = { item -> scope.launch { dao.deleteWorkout(item) } })
                            }
                            3 -> ProgressScreen(weights, profile.initialWeightKg, profile.goalWeightKg,
                                onAdd = { weightDialog = true },
                                onDelete = { item -> scope.launch { dao.deleteWeight(item) } })
                            else -> SettingsScreen(profile,
                                onSave = { updated -> scope.launch { store.update(updated) } },
                                onExport = {
                                    exportSnapshot = makeJson(profile, weights, meals, workouts, stepDays, cardioSessions, goals, favorites)
                                    exporter.launch("recomp-respaldo-$today.json")
                                },
                                updateMessage = updateMessage,
                                updateBusy = updateBusy,
                                downloadedUpdateReady = downloadedApk != null,
                                onCheckUpdates = { checkUpdates(true) },
                                onInstallDownloaded = installDownloaded
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                    }
                }
                if (updateDialog && availableUpdate != null) {
                    val candidate = availableUpdate!!
                    AlertDialog(
                        onDismissRequest = { updateDialog = false },
                        title = { Text("Actualización disponible") },
                        text = { Text("Recomp " + candidate.versionName + " está disponible. ¿Descargarla desde GitHub Releases e instalarla? Android solicitará tu confirmación.") },
                        confirmButton = {
                            TextButton(onClick = {
                                updateDialog = false
                                scope.launch {
                                    updateBusy = true
                                    updateMessage = "Descargando actualización..."
                                    updateProgress = 0
                                    try {
                                        downloadedApk = UpdateManager.download(
                                            this@MainActivity, candidate
                                        ) { progress -> updateProgress = progress }
                                        updateMessage = "Descarga verificada. Abriendo instalador..."
                                        installDownloaded()
                                    } catch (e: Exception) {
                                        updateMessage = "No se pudo actualizar: " + (e.message ?: "Error de red")
                                    } finally {
                                        updateBusy = false
                                    }
                                }
                            }) { Text("Descargar e instalar") }
                        },
                        dismissButton = {
                            TextButton(onClick = { updateDialog = false }) { Text("Más tarde") }
                        }
                    )
                }
                if (weightDialog) WeightDialog(onDismiss = { weightDialog = false }) { kg, waist ->
                    scope.launch { dao.insertWeight(WeightEntry(date = today, weightKg = kg, waistCm = waist)) }
                    weightDialog = false
                }
                if (goalsDialog) NutritionGoalsDialog(goals, { goalsDialog = false }) { updated ->
                    scope.launch { nutritionPrefs.saveGoals(updated); goalsDialog = false }
                }
                if (mealDialog) NutritionMealDialog(
                    existing = editingMeal,
                    date = today,
                    favorites = favorites,
                    onToggleFavorite = { id -> scope.launch { nutritionPrefs.toggleFavorite(id) } },
                    onDismiss = { mealDialog = false; editingMeal = null },
                    onSave = { item ->
                        scope.launch { if (item.id == 0L) dao.insertMeal(item) else dao.updateMeal(item) }
                        mealDialog = false; editingMeal = null
                    }
                )
                if (workoutDialog) WorkoutDialog(onDismiss = { workoutDialog = false }) { title, duration, notes ->
                    scope.launch { dao.insertWorkout(WorkoutEntry(date = today, name = title, minutes = duration, notes = notes)) }
                    workoutDialog = false
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(title: String, subtitle: String? = null) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(title, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        if (subtitle != null) Text(subtitle, fontSize = 12.sp, color = TextMuted)
    }
}

@Composable
private fun Panel(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(modifier, shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Surface)) {
        Column(Modifier.padding(17.dp), verticalArrangement = Arrangement.spacedBy(11.dp), content = content)
    }
}

@Composable
private fun Metric(label: String, value: String, subtitle: String = "", modifier: Modifier = Modifier) {
    Panel(modifier) {
        Text(label, color = TextMuted, fontSize = 12.sp)
        Text(value, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        if (subtitle.isNotEmpty()) Text(subtitle, color = TextMuted, fontSize = 11.sp)
    }
}

@Composable
private fun HomeScreen(
    profile: UserProfile,
    currentWeight: Double,
    waist: Double?,
    calories: Int,
    protein: Double,
    workouts: List<WorkoutEntry>,
    stepsToday: Int,
    cardioToday: Int,
    onWeight: () -> Unit,
    onMeal: () -> Unit,
    onWorkout: () -> Unit
) {
    SectionTitle("Tu resumen", "Una meta sostenible, un día a la vez")
    Panel {
        Text("PESO ACTUAL", fontSize = 12.sp, color = TextMuted)
        Text("${oneDecimal(currentWeight)} kg", fontSize = 40.sp, fontWeight = FontWeight.ExtraBold)
        val delta = profile.initialWeightKg - currentWeight
        Text(
            "Cambio desde el inicio: ${oneDecimal(currentWeight - profile.initialWeightKg)} kg  •  Meta ${oneDecimal(profile.goalWeightKg)} kg",
            color = TextMuted, fontSize = 12.sp
        )
        val total = abs(profile.goalWeightKg - profile.initialWeightKg)
        val fraction = if (total > 0) (abs(currentWeight - profile.initialWeightKg) / total).toFloat().coerceIn(0f, 1f) else 0f
        LinearProgressIndicator(
            progress = { fraction }, modifier = Modifier.fillMaxWidth().height(9.dp),
            color = Purple, trackColor = Secondary,
            strokeCap = StrokeCap.Round
        )
        if (waist != null) Text("Última cintura registrada: ${oneDecimal(waist)} cm", color = TextMuted, fontSize = 12.sp)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Metric("CALORÍAS HOY", "$calories", "Meta: ${profile.kcalTarget?.toString() ?: "sin configurar"}", Modifier.weight(1f))
        Metric("PROTEÍNA HOY", "${protein.toInt()} g", "Seguimiento diario", Modifier.weight(1f))
    }
    Panel {
        Text("Esta semana", fontWeight = FontWeight.SemiBold)
        val monday = LocalDate.now().minusDays((LocalDate.now().dayOfWeek.value - 1).toLong()).toString()
        Text("${workouts.count { it.date >= monday }} entrenamientos registrados", fontSize = 16.sp)
        Text("Empieza con 2 días de fuerza; aumenta a 3 si te recuperas bien.", fontSize = 12.sp, color = TextMuted)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Metric("PASOS HOY", "$stepsToday", "Sensor y manuales", Modifier.weight(1f))
        Metric("CAMINATAS / RUNNING", "$cardioToday", "Sesiones de hoy", Modifier.weight(1f))
    }
    Text("Acciones rápidas", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
    Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        Button(onClick = onWeight, modifier = Modifier.weight(1f), contentPadding = PaddingValues(8.dp)) {
            Icon(Icons.Default.Add, null, Modifier.size(17.dp)); Text("Peso", fontSize = 12.sp)
        }
        OutlinedButton(onClick = onMeal, modifier = Modifier.weight(1f), contentPadding = PaddingValues(8.dp)) {
            Text("+ Comida", fontSize = 12.sp)
        }
        OutlinedButton(onClick = onWorkout, modifier = Modifier.weight(1f), contentPadding = PaddingValues(8.dp)) {
            Text("+ Entreno", fontSize = 12.sp)
        }
    }
    Text("Las calorías son estimaciones orientativas; la app no reemplaza una valoración de salud.", fontSize = 11.sp, color = TextMuted)
}

@Composable
private fun FoodScreen(
    meals: List<MealEntry>, target: Int?, total: Int, protein: Double, goals: NutritionGoals,
    onGoals: () -> Unit, onDuplicate: (MealEntry) -> Unit,
    onAdd: () -> Unit, onDelete: (MealEntry) -> Unit, onEdit: (MealEntry) -> Unit
) {
    SectionTitle("Alimentación", "Registra lo que comes, sin alimentos prohibidos")
    Panel {
        Text("HOY", fontSize = 12.sp, color = TextMuted)
        Text("$total kcal", fontSize = 34.sp, fontWeight = FontWeight.Bold)
        val calorieGoal = goals.kcal ?: target?.toDouble()
        NutritionProgressRow("Calorías", KnownTotal(total.toDouble(), 0), calorieGoal, "kcal")
        if (goals.kcal == null && target == null) Text("Configura tu perfil o una meta manual.", color = TextMuted, fontSize = 12.sp)
        NutritionProgressRow("Proteína", KnownTotal(protein, 0), goals.protein)
        NutritionProgressRow("Carbohidratos", totalKnown(meals.map { it.carbohydrateGrams }), goals.carbs)
        NutritionProgressRow("Grasas", totalKnown(meals.map { it.fatGrams }), goals.fat)
        NutritionProgressRow("Fibra", totalKnown(meals.map { it.fiberGrams }), goals.fiber)
        OutlinedButton(onClick = onGoals, modifier = Modifier.fillMaxWidth()) { Text("Configurar metas") }
    }
    Button(onClick = onAdd, modifier = Modifier.fillMaxWidth()) {
        Icon(Icons.Default.Add, null); Spacer(Modifier.width(7.dp)); Text("Registrar comida")
    }
    Text("Comidas de hoy", fontWeight = FontWeight.Bold, fontSize = 18.sp)
    if (meals.isEmpty()) {
        Panel { Text("Aún no hay comidas registradas. Puedes empezar con tu próxima comida.", color = TextMuted) }
    } else meals.forEach { meal ->
        Panel {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(meal.name, fontWeight = FontWeight.SemiBold)
                    Text("${meal.calories} kcal  ·  ${oneDecimal(meal.proteinGrams)} g proteína", fontSize = 12.sp, color = TextMuted)
                    Text("C: " + (meal.carbohydrateGrams?.let(::oneDecimal) ?: "—") +
                        " · G: " + (meal.fatGrams?.let(::oneDecimal) ?: "—") +
                        " · Fibra: " + (meal.fiberGrams?.let(::oneDecimal) ?: "—") + " g",
                        fontSize = 12.sp, color = TextMuted)
                    if (meal.foodFdcId != null) Text("USDA FDC " + meal.foodFdcId, fontSize = 11.sp, color = TextMuted)
                }
                IconButton(onClick = { onDuplicate(meal) }) {
                    Icon(Icons.Default.ContentCopy, contentDescription = "Duplicar " + meal.name)
                }
                IconButton(onClick = { onEdit(meal) }) {
                    Icon(Icons.Default.Edit, contentDescription = "Editar " + meal.name)
                }
                IconButton(onClick = { onDelete(meal) }) {
                    Icon(Icons.Default.DeleteOutline, contentDescription = "Eliminar ${meal.name}", tint = TextMuted)
                }
            }
        }
    }
    Text("Busca alimentos USDA offline o introduce los valores de una etiqueta. Los nutrientes sin dato no equivalen a cero.", color = TextMuted, fontSize = 11.sp)
}

@Composable
private fun NutritionProgressRow(label: String, total: KnownTotal, target: Double?, unit: String = "g") {
    Text(label + ": " + oneDecimal(total.grams) + (target?.let { " / " + oneDecimal(it) } ?: "") + " " + unit,
        fontWeight = FontWeight.SemiBold)
    if (target != null) {
        val progress = goalProgress(total, target)
        LinearProgressIndicator(progress = { progress.fraction }, modifier = Modifier.fillMaxWidth().height(7.dp),
            color = Purple, trackColor = Secondary, strokeCap = StrokeCap.Round)
        if (progress.remaining != null) Text("Restante: " + oneDecimal(progress.remaining) + " " + unit, color = TextMuted, fontSize = 11.sp)
    }
    if (total.missing > 0) Text("Subtotal conocido · " + total.missing + " registros sin dato", color = TextMuted, fontSize = 11.sp)
}

@Composable
private fun TrainingScreen(
    workouts: List<WorkoutEntry>, today: String,
    onAdd: () -> Unit, onDelete: (WorkoutEntry) -> Unit
) {
    SectionTitle("Entrenamiento", "Mejora poco a poco; la constancia importa más que la intensidad")
    Panel {
        Text("Ejemplo de rutina para principiantes", fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Text("Semanas 1–2: 2 sesiones de fuerza. Desde la semana 3: hasta 3 sesiones si te recuperas bien.", color = TextMuted, fontSize = 12.sp)
        Routine.forEach { (exercise, reps) ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(exercise, Modifier.weight(1f), fontSize = 13.sp)
                Text(reps, fontSize = 12.sp, color = Purple, fontWeight = FontWeight.Medium)
            }
            HorizontalDivider(color = Secondary)
        }
        Text("Calienta 5 min. Descansa 60–120 s entre series. Detén el ejercicio ante dolor o mareo.", color = TextMuted, fontSize = 11.sp)
    }
    Panel {
        Text("Actividad ligera", fontWeight = FontWeight.SemiBold)
        Text("Camina 15–20 minutos al inicio. Aumenta progresivamente hacia 150 min/semana según tolerancia.", fontSize = 12.sp, color = TextMuted)
    }
    Button(onClick = onAdd, Modifier.fillMaxWidth()) {
        Icon(Icons.Default.Add, null); Spacer(Modifier.width(8.dp)); Text("Registrar entrenamiento")
    }
    Text("Historial de entrenamientos", fontWeight = FontWeight.Bold, fontSize = 18.sp)
    if (workouts.isEmpty()) Panel { Text("Aún no registras entrenamientos.", color = TextMuted) }
    else workouts.take(25).forEach { item ->
        Panel {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(item.name, fontWeight = FontWeight.Medium)
                    Text("${displayDate(item.date)} · ${item.minutes} min", fontSize = 12.sp, color = TextMuted)
                    if (item.notes.isNotBlank()) Text(item.notes, fontSize = 12.sp, color = TextMuted)
                }
                if (item.date == today) Icon(Icons.Default.CheckCircle, null, tint = Success, modifier = Modifier.size(18.dp))
                IconButton(onClick = { onDelete(item) }) { Icon(Icons.Default.DeleteOutline, "Eliminar", tint = TextMuted) }
            }
        }
    }
}

@Composable
private fun ProgressScreen(
    weights: List<WeightEntry>, initialWeight: Double, goal: Double,
    onAdd: () -> Unit, onDelete: (WeightEntry) -> Unit
) {
    SectionTitle("Progreso", "Mide tendencias, no días aislados")
    Panel {
        Text("Historial de peso", fontSize = 18.sp, fontWeight = FontWeight.Bold)
        if (weights.size >= 2) WeightChart(weights.take(20).reversed())
        else Text("Registra al menos dos mediciones para ver la gráfica.", color = TextMuted, fontSize = 12.sp)
        val current = weights.firstOrNull()?.weightKg ?: initialWeight
        Text("Inicio: ${oneDecimal(initialWeight)} kg  ·  Actual: ${oneDecimal(current)} kg  ·  Meta: ${oneDecimal(goal)} kg", color = TextMuted, fontSize = 12.sp)
    }
    Button(onClick = onAdd, Modifier.fillMaxWidth()) {
        Icon(Icons.Default.Add, null); Spacer(Modifier.width(8.dp)); Text("Registrar peso y cintura")
    }
    Text("Mediciones", fontWeight = FontWeight.Bold, fontSize = 18.sp)
    if (weights.isEmpty()) Panel { Text("Todavía no has añadido ninguna medición.", color = TextMuted) }
    else weights.take(35).forEach { item ->
        Panel {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("${oneDecimal(item.weightKg)} kg", fontWeight = FontWeight.Bold)
                    Text("${displayDate(item.date)}${item.waistCm?.let { " · cintura ${oneDecimal(it)} cm" } ?: ""}", fontSize = 12.sp, color = TextMuted)
                }
                IconButton(onClick = { onDelete(item) }) { Icon(Icons.Default.DeleteOutline, "Eliminar", tint = TextMuted) }
            }
        }
    }
    Text("Para un seguimiento útil: pésate en condiciones parecidas varias mañanas por semana y compara promedios.", color = TextMuted, fontSize = 11.sp)
}

@Composable
private fun WeightChart(entries: List<WeightEntry>) {
    val values = entries.map { it.weightKg }
    val min = (values.minOrNull() ?: 0.0) - 0.7
    val max = (values.maxOrNull() ?: 1.0) + 0.7
    val range = (max - min).coerceAtLeast(1.0)
    Canvas(Modifier.fillMaxWidth().height(165.dp).background(Secondary, RoundedCornerShape(12.dp)).padding(14.dp)) {
        val w = size.width
        val h = size.height
        val positions = values.mapIndexed { index, value ->
            Offset(w * index / (values.size - 1).toFloat(), ((max - value) / range * h).toFloat())
        }
        for (i in 0 until positions.lastIndex) {
            drawLine(Purple, positions[i], positions[i + 1], strokeWidth = 4.dp.toPx(), cap = StrokeCap.Round)
        }
        positions.forEach { drawCircle(Success, radius = 3.5.dp.toPx(), center = it) }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(displayDate(entries.first().date), color = TextMuted, fontSize = 11.sp)
        Text(displayDate(entries.last().date), color = TextMuted, fontSize = 11.sp)
    }
}

@Composable
private fun SettingsScreen(
    profile: UserProfile,
    onSave: (UserProfile) -> Unit,
    onExport: () -> Unit,
    isFirstLaunch: Boolean = false,
    updateMessage: String = "",
    updateBusy: Boolean = false,
    downloadedUpdateReady: Boolean = false,
    onCheckUpdates: () -> Unit = {},
    onInstallDownloaded: () -> Unit = {}
) {
    var age by remember(profile) { mutableStateOf(profile.age.takeIf { it > 0 }?.toString() ?: "") }
    var height by remember(profile) { mutableStateOf(profile.heightCm.takeIf { it > 0 }?.toString() ?: "") }
    var startWeight by remember(profile) { mutableStateOf(profile.initialWeightKg.takeIf { it > 0 }?.toString() ?: "") }
    var goalWeight by remember(profile) { mutableStateOf(profile.goalWeightKg.takeIf { it > 0 }?.toString() ?: "") }
    var sex by remember(profile) { mutableStateOf(profile.formula) }
    var activity by remember(profile) { mutableStateOf(profile.activity) }
    var objective by remember(profile) { mutableStateOf(profile.objective) }
    val updated = profile.copy(
        age = age.toIntOrNull() ?: profile.age,
        heightCm = height.toIntOrNull() ?: profile.heightCm,
        initialWeightKg = startWeight.parseDecimal() ?: profile.initialWeightKg,
        goalWeightKg = goalWeight.parseDecimal() ?: profile.goalWeightKg,
        formula = sex,
        activity = activity,
        objective = objective
    )
    SectionTitle(
        if (isFirstLaunch) "Crea tu perfil" else "Ajustes",
        if (isFirstLaunch) "Personaliza Recomp antes de empezar. No usamos datos de ejemplo." else "Configura los datos de tu plan"
    )
    Panel {
        Text("Perfil y objetivo", fontWeight = FontWeight.Bold, fontSize = 18.sp)
        NumberInput("Edad (años)", age, { age = it }, false)
        NumberInput("Estatura (cm)", height, { height = it }, false)
        NumberInput("Peso inicial (kg)", startWeight, { startWeight = it })
        NumberInput("Meta de peso inicial (kg)", goalWeight, { goalWeight = it })
        Text("Fórmula metabólica para estimar las calorías", fontSize = 13.sp, fontWeight = FontWeight.Medium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = sex == "masculina", onClick = { sex = "masculina" }, label = { Text("Masculina", fontSize = 12.sp) })
            FilterChip(selected = sex == "femenina", onClick = { sex = "femenina" }, label = { Text("Femenina", fontSize = 12.sp) })
        }
        Text("Selecciona la variante de la ecuación de gasto energético; no describe tu identidad de género.", color = TextMuted, fontSize = 11.sp)
        Text("Nivel de actividad habitual", fontSize = 13.sp, fontWeight = FontWeight.Medium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = activity == "sedentaria", onClick = { activity = "sedentaria" }, label = { Text("Sedentaria") })
            FilterChip(selected = activity == "ligera", onClick = { activity = "ligera" }, label = { Text("Ligera") })
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = activity == "moderada", onClick = { activity = "moderada" }, label = { Text("Moderada") })
            FilterChip(selected = activity == "intensa", onClick = { activity = "intensa" }, label = { Text("Intensa") })
        }
        Text("Objetivo personal", fontSize = 13.sp, fontWeight = FontWeight.Medium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = objective == "perder_grasa", onClick = { objective = "perder_grasa" }, label = { Text("Perder grasa") })
            FilterChip(selected = objective == "recomposicion", onClick = { objective = "recomposicion" }, label = { Text("Recomposición") })
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = objective == "mantener", onClick = { objective = "mantener" }, label = { Text("Mantener") })
            FilterChip(selected = objective == "ganar_musculo", onClick = { objective = "ganar_musculo" }, label = { Text("Ganar músculo") })
        }
        val parsedAge = age.toIntOrNull()
        val parsedHeight = height.toIntOrNull()
        val valid = parsedAge != null && parsedAge in 18..100 &&
            parsedHeight != null && parsedHeight in 100..240 &&
            (startWeight.parseDecimal() ?: 0.0) in 30.0..400.0 &&
            (goalWeight.parseDecimal() ?: 0.0) in 30.0..400.0 &&
            sex in listOf("masculina", "femenina") && activity.isNotBlank() && objective.isNotBlank()
        Button(onClick = { onSave(updated) }, enabled = valid, modifier = Modifier.fillMaxWidth()) {
            Text(if (isFirstLaunch) "Comenzar" else "Guardar ajustes")
        }
    }
    Panel {
        Text("Gasto energético estimado", fontWeight = FontWeight.Bold)
        val target = updated.kcalTarget
        if (target == null) Text("Escoge una fórmula para ver un cálculo aproximado.", color = TextMuted)
        else {
            Text("$target kcal/día", color = Purple, fontWeight = FontWeight.Bold, fontSize = 30.sp)
            Text("Estimación según actividad y objetivo elegido; no es una prescripción. No se ajusta automáticamente.", fontSize = 12.sp, color = TextMuted)
        }
    }
    if (!isFirstLaunch) Panel {
        Text("Actualizaciones", fontWeight = FontWeight.Bold)
        Text(
            if (BuildConfig.DEBUG) "Compilación de desarrollo: para actualizaciones sobre la versión instalada se necesita una APK firmada."
            else "Recomp busca nuevas versiones firmadas en GitHub Releases cada vez que lo abres.",
            color = TextMuted, fontSize = 12.sp
        )
        OutlinedButton(
            onClick = onCheckUpdates,
            enabled = !updateBusy,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Default.Refresh, null)
            Spacer(Modifier.width(8.dp))
            Text(if (updateBusy) "Comprobando o descargando..." else "Buscar actualizaciones")
        }
        if (downloadedUpdateReady) {
            Button(onClick = onInstallDownloaded, modifier = Modifier.fillMaxWidth()) {
                Text("Instalar APK descargado")
            }
        }
        if (updateMessage.isNotBlank()) Text(updateMessage, color = TextMuted, fontSize = 12.sp)
    }
    if (!isFirstLaunch) Panel {
        Text("Privacidad y datos", fontWeight = FontWeight.Bold)
        Text("Los registros se guardan únicamente en este teléfono. La app no solicita internet ni crea una cuenta.", color = TextMuted, fontSize = 12.sp)
        OutlinedButton(onClick = onExport, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.FileDownload, null); Spacer(Modifier.width(8.dp)); Text("Exportar respaldo JSON")
        }
        Text("El archivo exportado contiene datos personales de salud: consérvalo en un lugar privado. La importación estará disponible en una futura versión.", fontSize = 11.sp, color = TextMuted)
    }
}

@Composable
private fun NumberInput(label: String, value: String, onChange: (String) -> Unit, decimal: Boolean = true) {
    OutlinedTextField(
        value = value, onValueChange = onChange, label = { Text(label) },
        singleLine = true, modifier = Modifier.fillMaxWidth(),
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
            keyboardType = if (decimal) androidx.compose.ui.text.input.KeyboardType.Decimal
                else androidx.compose.ui.text.input.KeyboardType.Number
        )
    )
}

@Composable
private fun WeightDialog(onDismiss: () -> Unit, onSave: (Double, Double?) -> Unit) {
    var kg by remember { mutableStateOf("") }
    var waist by remember { mutableStateOf("") }
    val weight = kg.parseDecimal()
    val waistNum = waist.parseDecimal()
    val valid = weight != null && weight in 30.0..400.0 && (waist.isBlank() || (waistNum != null && waistNum in 30.0..250.0))
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Registrar medición") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Fecha: ${displayDate(LocalDate.now().toString())}", color = TextMuted, fontSize = 12.sp)
                NumberInput("Peso (kg)", kg, { kg = it })
                NumberInput("Cintura (cm) · opcional", waist, { waist = it })
            }
        },
        confirmButton = { TextButton(enabled = valid, onClick = { onSave(weight!!, waistNum) }) { Text("Guardar") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@Composable
private fun WorkoutDialog(onDismiss: () -> Unit, onSave: (String, Int, String) -> Unit) {
    var title by remember { mutableStateOf("Fuerza cuerpo completo") }
    var minutes by remember { mutableStateOf("35") }
    var notes by remember { mutableStateOf("") }
    val mins = minutes.toIntOrNull()
    val valid = title.isNotBlank() && mins != null && mins in 1..360
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Registrar entrenamiento") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                OutlinedTextField(value = title, onValueChange = { title = it },
                    label = { Text("Tipo de entrenamiento") }, modifier = Modifier.fillMaxWidth())
                NumberInput("Duración (minutos)", minutes, { minutes = it }, false)
                OutlinedTextField(value = notes, onValueChange = { notes = it },
                    label = { Text("Notas · opcional") }, modifier = Modifier.fillMaxWidth(), maxLines = 3)
            }
        },
        confirmButton = { TextButton(enabled = valid, onClick = { onSave(title.trim(), mins!!, notes.trim()) }) { Text("Guardar") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

private fun oneDecimal(number: Double): String = String.format(Locale.US, "%.1f", number)
private fun String.parseDecimal(): Double? = replace(',', '.').toDoubleOrNull()
private fun displayDate(raw: String): String = runCatching {
    LocalDate.parse(raw).format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))
}.getOrDefault(raw)

private fun makeJson(
    p: UserProfile,
    weights: List<WeightEntry>,
    meals: List<MealEntry>,
    workouts: List<WorkoutEntry>,
    stepDays: List<StepDay>,
    cardioSessions: List<CardioSession>,
    goals: NutritionGoals,
    favorites: Set<Long>
): String = JSONObject().apply {
    put("format", "recomp-backup-v2")
    put("exported_at", LocalDate.now().toString())
    put("profile", JSONObject().apply {
        put("age", p.age); put("height_cm", p.heightCm)
        put("starting_weight_kg", p.initialWeightKg); put("goal_weight_kg", p.goalWeightKg)
        put("formula", p.formula); put("activity", p.activity); put("objective", p.objective); put("deficit_kcal", p.deficitKcal)
    })
    put("nutrition_goals", JSONObject().apply {
        put("kcal", goals.kcal ?: JSONObject.NULL); put("protein_g", goals.protein ?: JSONObject.NULL)
        put("carbohydrate_g", goals.carbs ?: JSONObject.NULL); put("fat_g", goals.fat ?: JSONObject.NULL)
        put("fiber_g", goals.fiber ?: JSONObject.NULL)
    })
    put("favorite_fdc_ids", JSONArray(favorites.sorted()))
    put("weights", JSONArray().also { array -> weights.forEach { w ->
        array.put(JSONObject().apply {
            put("date", w.date); put("weight_kg", w.weightKg)
            put("waist_cm", w.waistCm ?: JSONObject.NULL)
        })
    } })
    put("meals", JSONArray().also { array -> meals.forEach { m ->
        array.put(JSONObject().apply {
            put("date", m.date); put("name", m.name)
            put("calories", m.calories); put("protein_g", m.proteinGrams)
            put("carbohydrate_g", m.carbohydrateGrams ?: JSONObject.NULL)
            put("fat_g", m.fatGrams ?: JSONObject.NULL)
            put("fiber_g", m.fiberGrams ?: JSONObject.NULL)
            put("food_fdc_id", m.foodFdcId ?: JSONObject.NULL)
            put("portion_g", m.portionGrams ?: JSONObject.NULL)
        })
    } })
    put("step_days", JSONArray().also { array -> stepDays.forEach { d ->
        array.put(JSONObject().apply {
            put("date", d.date); put("sensor_steps", d.sensorSteps)
            put("manual_steps", d.manualSteps)
        })
    } })
    put("cardio_sessions", JSONArray().also { array -> cardioSessions.forEach { s ->
        array.put(JSONObject().apply {
            put("date", s.date); put("activity", s.activity)
            put("duration_seconds", s.durationSeconds)
            put("distance_km", s.distanceKm ?: JSONObject.NULL)
            put("notes", s.notes)
        })
    } })
    put("workouts", JSONArray().also { array -> workouts.forEach { w ->
        array.put(JSONObject().apply {
            put("date", w.date); put("name", w.name)
            put("minutes", w.minutes); put("notes", w.notes)
        })
    } })
}.toString(2)
