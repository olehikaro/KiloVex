package dev.oleghikaro.kilovex.ui.settings

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.oleghikaro.kilovex.AppGraph
import dev.oleghikaro.kilovex.data.SecurePrefs
import dev.oleghikaro.kilovex.data.UserProfile
import dev.oleghikaro.kilovex.service.ReminderWorker
import dev.oleghikaro.kilovex.ui.theme.KiloColors
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    graph: AppGraph,
    onToast: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    val hasKey by graph.prefs.hasApiKey.collectAsState()
    val profile by graph.prefs.profile.collectAsState()
    val reminders by graph.prefs.reminders.collectAsState()
    val defaultRest by graph.prefs.defaultRestSec.collectAsState()
    val bodyGender by graph.prefs.bodyGender.collectAsState()

    var apiKeyDraft by remember { mutableStateOf("") }
    var testingKey by remember { mutableStateOf(false) }

    var weightDraft by remember(profile.weightKg) { mutableStateOf(profile.weightKg.toString()) }
    var goalDraft by remember(profile.goal) { mutableStateOf(profile.goal) }
    var expDraft by remember(profile.experience) { mutableStateOf(profile.experience) }
    var injuriesDraft by remember(profile.injuries) { mutableStateOf(profile.injuries) }

    val context = androidx.compose.ui.platform.LocalContext.current

    val notifPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    val exportJsonLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            scope.launch {
                graph.backup.exportJson(uri)
                    .onSuccess { n -> onToast("Бэкап сохранён ($n тренировок)") }
                    .onFailure { e -> onToast("Ошибка: ${e.localizedMessage}") }
            }
        }
    }

    val importJsonLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                graph.backup.importJson(uri)
                    .onSuccess { n -> onToast("Восстановлено $n тренировок") }
                    .onFailure { e -> onToast("Ошибка импорта: ${e.localizedMessage}") }
            }
        }
    }

    val exportCsvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) {
            scope.launch {
                graph.backup.exportCsv(uri)
                    .onSuccess { n -> onToast("CSV экспортирован ($n подходов)") }
                    .onFailure { e -> onToast("Ошибка: ${e.localizedMessage}") }
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(KiloColors.AmoledBlack),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text("Профиль и настройки", style = MaterialTheme.typography.headlineMedium)
        }

        // Gemini BYOK + Step-by-step API key tutorial
        item {
            var showKeyGuide by remember(hasKey) { mutableStateOf(!hasKey) }
            val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager

            SectionCard("ИИ-тренер (Gemini)") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        if (hasKey) "Подключён" else "Ключ не задан",
                        fontSize = 12.sp,
                        color = if (hasKey) KiloColors.Mint else KiloColors.Amber,
                        maxLines = 1,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = { showKeyGuide = !showKeyGuide },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.HelpOutline, null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            if (showKeyGuide) "Скрыть" else "Инструкция",
                            fontSize = 11.sp,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                if (showKeyGuide) {
                    Surface(
                        color = KiloColors.CardElevated,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().border(1.dp, KiloColors.Hairline, RoundedCornerShape(12.dp))
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                "Как получить бесплатный ключ за 1 минуту:",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = androidx.compose.ui.graphics.Color.White
                            )
                            Text("1. Открой Google AI Studio и войди в Google-аккаунт (если сайт не открывается — включи VPN).", fontSize = 12.sp, color = KiloColors.TextSecondary)
                            Text("2. Нажми «Create API key» → выбери или создай проект → скопируй ключ (начинается с AIza…).", fontSize = 12.sp, color = KiloColors.TextSecondary)
                            Text("3. Вставь ключ ниже → «Сохранить» → «Проверить».", fontSize = 12.sp, color = KiloColors.TextSecondary)
                            Text(
                                "Бесплатный тариф, карта не нужна. Ключ шифруется через Android Keystore и хранится только на твоём телефоне.",
                                fontSize = 11.sp,
                                color = KiloColors.Mint
                            )
                            OutlinedButton(
                                onClick = {
                                    runCatching {
                                        context.startActivity(
                                            android.content.Intent(
                                                android.content.Intent.ACTION_VIEW,
                                                android.net.Uri.parse("https://aistudio.google.com/apikey")
                                            )
                                        )
                                    }
                                },
                                modifier = Modifier.fillMaxWidth().padding(top = 2.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.OpenInNew, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Открыть Google AI Studio", fontSize = 12.sp)
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = apiKeyDraft,
                    onValueChange = { apiKeyDraft = it },
                    label = { Text("API-ключ из Google AI Studio") },
                    visualTransformation = PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(
                            onClick = {
                                val clip = clipboard?.primaryClip?.getItemAt(0)?.text?.toString()?.trim().orEmpty()
                                if (clip.isNotBlank()) {
                                    apiKeyDraft = clip
                                    onToast("Ключ вставлен из буфера")
                                } else {
                                    onToast("Буфер обмена пуст")
                                }
                            }
                        ) {
                            Icon(Icons.Default.ContentPaste, "Вставить", tint = KiloColors.TextSecondary, modifier = Modifier.size(18.dp))
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        enabled = apiKeyDraft.isNotBlank(),
                        onClick = {
                            graph.prefs.setApiKey(apiKeyDraft)
                            apiKeyDraft = ""
                            onToast("API-ключ зашифрован и сохранён")
                        }
                    ) { Text("Сохранить") }
                    OutlinedButton(
                        enabled = hasKey && !testingKey,
                        onClick = {
                            testingKey = true
                            scope.launch {
                                val res = graph.gemini.testApiKey(graph.prefs.getApiKey())
                                testingKey = false
                                res.onSuccess { onToast(it) }.onFailure { onToast(it.localizedMessage ?: "Ошибка") }
                            }
                        }
                    ) { Text(if (testingKey) "Проверка..." else "Проверить") }
                }
                Text(
                    "Приложение само выбирает лучшую доступную бесплатную модель и при лимите переключается на более лёгкую.",
                    fontSize = 11.sp,
                    color = KiloColors.TextMuted
                )
            }
        }

        // Profile
        item {
            SectionCard("Профиль атлета") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("3D-модель тела", fontSize = 12.sp, color = KiloColors.TextSecondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("male" to "Мужское", "female" to "Женское").forEach { (key, label) ->
                            FilterChip(
                                selected = bodyGender == key,
                                onClick = {
                                    if (bodyGender != key) {
                                        graph.prefs.setBodyGender(key)
                                        onToast(if (key == "female") "Выбрана женская 3D-модель" else "Выбрана мужская 3D-модель")
                                    }
                                },
                                label = { Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = weightDraft,
                    onValueChange = { weightDraft = it },
                    label = { Text("Вес тела (кг)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Гипертрофия", "Сила", "Похудение", "Рекомпозиция").forEach { g ->
                        FilterChip(selected = goalDraft == g, onClick = { goalDraft = g }, label = { Text(g, fontSize = 11.sp) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Новичок", "Средний", "Продвинутый").forEach { ex ->
                        FilterChip(selected = expDraft == ex, onClick = { expDraft = ex }, label = { Text(ex, fontSize = 11.sp) })
                    }
                }
                OutlinedTextField(
                    value = injuriesDraft,
                    onValueChange = { injuriesDraft = it },
                    label = { Text("Травмы / ограничения") },
                    modifier = Modifier.fillMaxWidth()
                )
                Button(onClick = {
                    val raw = weightDraft.replace(',', '.').toDoubleOrNull()
                    if (raw == null || raw < dev.oleghikaro.kilovex.domain.TrainingMath.MIN_BODY_WEIGHT_KG || raw > dev.oleghikaro.kilovex.domain.TrainingMath.MAX_BODY_WEIGHT_KG) {
                        onToast("Укажи реальный вес тела: 30–250 кг")
                        return@Button
                    }
                    graph.prefs.saveProfile(UserProfile(raw, goalDraft, expDraft, injuriesDraft.trim()))
                    onToast("Профиль сохранён")
                }) { Text("Сохранить профиль") }
            }
        }

        // Rest timer default
        item {
            SectionCard("Таймер отдыха по умолчанию") {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(60, 90, 120, 180).forEach { sec ->
                        FilterChip(
                            selected = defaultRest == sec,
                            onClick = { graph.prefs.setDefaultRestSec(sec) },
                            label = { Text("${sec}с", fontSize = 12.sp) }
                        )
                    }
                }
            }
        }

        // Reminders
        item {
            SectionCard("Напоминания о тренировках") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Включить напоминания", fontSize = 14.sp)
                    Switch(
                        checked = reminders.enabled,
                        onCheckedChange = { on ->
                            if (on && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                            val updated = reminders.copy(enabled = on)
                            graph.prefs.saveReminders(updated)
                            ReminderWorker.schedule(context, on)
                        }
                    )
                }
                val days = listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс")
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    days.forEachIndexed { idx, label ->
                        val bit = 1 shl idx
                        val selected = (reminders.daysMask and bit) != 0
                        FilterChip(
                            selected = selected,
                            onClick = {
                                val updated = reminders.copy(daysMask = reminders.daysMask xor bit)
                                graph.prefs.saveReminders(updated)
                            },
                            label = { Text(label, fontSize = 11.sp) }
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("Время: ${String.format(java.util.Locale.US, "%02d:%02d", reminders.hour, reminders.minute)}", fontSize = 13.sp, color = KiloColors.TextSecondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(9, 14, 18, 20).forEach { h ->
                            FilterChip(
                                selected = reminders.hour == h,
                                onClick = { graph.prefs.saveReminders(reminders.copy(hour = h, minute = 0)) },
                                label = { Text("${h}:00", fontSize = 11.sp) }
                            )
                        }
                    }
                }
                Text("Умное напоминание: если не тренировался ${reminders.smartNudgeDays} дн.", fontSize = 12.sp, color = KiloColors.TextSecondary)
                Slider(
                    value = reminders.smartNudgeDays.toFloat(),
                    onValueChange = { graph.prefs.saveReminders(reminders.copy(smartNudgeDays = it.toInt())) },
                    valueRange = 2f..7f,
                    steps = 4
                )
            }
        }

        // Backup & Export
        item {
            SectionCard("Резервное копирование (100% локально)") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = { exportJsonLauncher.launch("kilovex_backup.json") },
                        modifier = Modifier.weight(1f)
                    ) { Text("Экспорт JSON", fontSize = 12.sp) }
                    OutlinedButton(
                        onClick = { importJsonLauncher.launch(arrayOf("application/json", "*/*")) },
                        modifier = Modifier.weight(1f)
                    ) { Text("Импорт JSON", fontSize = 12.sp) }
                }
                OutlinedButton(
                    onClick = { exportCsvLauncher.launch("kilovex_workouts.csv") },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Экспорт тренировок в CSV", fontSize = 12.sp) }
            }
        }

        item {
            Text(
                "KiloVex v1.0.0 • Offline-first • Все данные и API-ключ хранятся только на вашем устройстве.\n3D-модель мышц: Heatsy Body Model / Z-Anatomy / BodyParts3D (CC BY-SA 4.0).",
                color = KiloColors.TextMuted,
                fontSize = 11.sp,
                modifier = Modifier.padding(vertical = 6.dp)
            )
        }
    }
}

@Composable
private fun SectionCard(title: String, content: @Composable () -> Unit) {
    Surface(
        color = KiloColors.Card,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().border(1.dp, KiloColors.Border, RoundedCornerShape(16.dp))
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = KiloColors.TextPrimary)
            content()
        }
    }
}
