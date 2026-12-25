package dev.oleghikaro.kilovex.ui.coach

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import androidx.compose.ui.platform.LocalContext
import dev.oleghikaro.kilovex.AppGraph
import dev.oleghikaro.kilovex.ai.AiProgramProposal
import dev.oleghikaro.kilovex.ai.AiTemplateProposal
import dev.oleghikaro.kilovex.ai.ContextBuilder
import dev.oleghikaro.kilovex.ai.GeminiClient
import dev.oleghikaro.kilovex.ai.GeminiStreamEvent
import dev.oleghikaro.kilovex.ai.TrainingContextSummary
import dev.oleghikaro.kilovex.data.ChatMessageEntity
import dev.oleghikaro.kilovex.data.ExerciseEntity
import dev.oleghikaro.kilovex.data.PhotoStore
import dev.oleghikaro.kilovex.data.TemplateExerciseEntity
import dev.oleghikaro.kilovex.data.WorkoutTemplateEntity
import dev.oleghikaro.kilovex.domain.ExerciseMatcher
import dev.oleghikaro.kilovex.domain.TrainingMath
import dev.oleghikaro.kilovex.ui.theme.KiloColors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

@Composable
fun CoachScreen(
    graph: AppGraph,
    onOpenSettings: () -> Unit,
    onMessageToast: (String) -> Unit,
    initialPrompt: String? = null,
    onConsumeInitialPrompt: () -> Unit = {},
    openProgramWizardInitially: Boolean = false,
    onConsumeOpenWizard: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val messages by graph.db.chatDao().observeMessages().collectAsState(initial = emptyList())
    val hasApiKey by graph.prefs.hasApiKey.collectAsState()
    val profile by graph.prefs.profile.collectAsState()

    var input by remember { mutableStateOf("") }
    var attachedImageUri by remember { mutableStateOf<String?>(null) }
    var isStreaming by remember { mutableStateOf(false) }
    var streamingText by remember { mutableStateOf("") }
    var activeJob by remember { mutableStateOf<Job?>(null) }
    var contextPreview by remember { mutableStateOf<TrainingContextSummary?>(null) }
    var showContextDialog by remember { mutableStateOf(false) }
    var showProgramWizard by remember { mutableStateOf(false) }

    val listState = rememberLazyListState()
    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val copy = PhotoStore.import(context, uri)
            if (copy != null) {
                PhotoStore.delete(context, attachedImageUri)
                attachedImageUri = copy
            } else {
                onMessageToast("Не удалось прочитать фото")
            }
        }
    }

    LaunchedEffect(profile, messages.size) {
        contextPreview = ContextBuilder.build(graph.db, profile)
    }

    LaunchedEffect(openProgramWizardInitially) {
        if (openProgramWizardInitially) {
            onConsumeOpenWizard()
            showProgramWizard = true
        }
    }

    LaunchedEffect(messages.size, streamingText) {
        if (messages.isNotEmpty() || streamingText.isNotEmpty()) {
            listState.animateScrollToItem((messages.size + if (streamingText.isNotEmpty()) 1 else 0).coerceAtLeast(1) - 1)
        }
    }

    fun sendPrompt(rawText: String) {
        val text = rawText.trim()
        if (text.isEmpty() || isStreaming) return
        if (!hasApiKey) {
            onMessageToast("Сначала добавь API-ключ Gemini в Профиле")
            onOpenSettings()
            return
        }
        val img = attachedImageUri
        input = ""
        attachedImageUri = null
        isStreaming = true
        streamingText = ""

        activeJob = scope.launch {
            try {
                val historySnapshot = messages
                graph.db.chatDao().insert(
                    ChatMessageEntity(
                        role = "user",
                        text = text,
                        timestamp = System.currentTimeMillis(),
                        imageUri = img
                    )
                )
                val ctx = ContextBuilder.build(graph.db, profile)
                contextPreview = ctx
                var fullReply = ""
                var proposalJson: String? = null
                var errorText: String? = null

                graph.gemini.streamChat(
                    apiKey = graph.prefs.getApiKey(),
                    contextSummary = ctx.text,
                    history = historySnapshot,
                    userText = text,
                    imageUri = img
                ).collect { ev ->
                    when (ev) {
                        is GeminiStreamEvent.TextDelta -> {
                            fullReply += ev.text
                            streamingText = fullReply
                        }
                        is GeminiStreamEvent.ProposedTemplate -> {
                            proposalJson = ev.proposal.toJson()
                        }
                        is GeminiStreamEvent.ProposedProgram -> {
                            proposalJson = ev.program.toJson()
                        }
                        is GeminiStreamEvent.Error -> {
                            errorText = ev.message
                        }
                    }
                }

                val extracted = if (errorText == null) GeminiClient.extractProposalFromText(fullReply) else null
                val finalProposalJson = proposalJson ?: extracted?.proposalJson
                val finalText = when {
                    errorText != null -> "⚠️ $errorText"
                    extracted != null && extracted.cleanText.isNotBlank() -> extracted.cleanText
                    finalProposalJson != null -> "Собрал план — нажми кнопку ниже, чтобы сохранить его."
                    else -> "Ответ пустой. Попробуй переформулировать запрос."
                }

                graph.db.chatDao().insert(
                    ChatMessageEntity(
                        role = "model",
                        text = finalText,
                        timestamp = System.currentTimeMillis(),
                        proposedTemplateJson = finalProposalJson
                    )
                )
            } catch (e: CancellationException) {
                throw e
            } finally {
                streamingText = ""
                isStreaming = false
                activeJob = null
            }
        }
    }

    LaunchedEffect(initialPrompt) {
        if (!initialPrompt.isNullOrBlank()) {
            val prompt = initialPrompt
            onConsumeInitialPrompt()
            if (hasApiKey && !isStreaming) {
                sendPrompt(prompt)
            } else {
                input = prompt
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(KiloColors.AmoledBlack)) {
        // Minimal Header
        Surface(color = KiloColors.Surface) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.AutoAwesome, null, tint = KiloColors.Crimson, modifier = Modifier.size(20.dp))
                    Text("ИИ-Тренер", style = MaterialTheme.typography.titleMedium)
                    if (!hasApiKey) {
                        Text(
                            "Нет ключа",
                            fontSize = 11.sp,
                            color = KiloColors.Amber,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(KiloColors.Amber.copy(alpha = 0.14f))
                                .clickable { onOpenSettings() }
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (contextPreview != null) {
                        IconButton(onClick = { showContextDialog = true }) {
                            Icon(Icons.Default.Info, "Контекст", tint = KiloColors.TextMuted, modifier = Modifier.size(20.dp))
                        }
                    }
                    IconButton(onClick = {
                        activeJob?.cancel()
                        activeJob = null
                        isStreaming = false
                        streamingText = ""
                        scope.launch {
                            val photos = graph.db.chatDao().getAll().mapNotNull { it.imageUri }
                            graph.db.chatDao().clear()
                            photos.forEach { PhotoStore.delete(context, it) }
                        }
                    }) {
                        Icon(Icons.Default.DeleteSweep, "Очистить чат", tint = KiloColors.TextMuted)
                    }
                }
            }
        }
        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(KiloColors.Hairline))

        if (!hasApiKey) {
            Surface(
                color = KiloColors.Crimson.copy(alpha = 0.12f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp)
                    .clickable { onOpenSettings() }
            ) {
                Text(
                    "Добавь бесплатный ключ Gemini в Профиле, чтобы включить тренера.",
                    fontSize = 12.sp,
                    color = KiloColors.TextPrimary,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        // Messages
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (messages.isEmpty() && !isStreaming) {
                item {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 36.dp, horizontal = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Default.AutoAwesome, null, tint = KiloColors.Crimson, modifier = Modifier.size(34.dp))
                        Text("Персональный тренер", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = Color.White)
                        Text(
                            "Знает твои веса, объём и нагрузку мышц",
                            color = KiloColors.TextSecondary,
                            fontSize = 13.sp
                        )
                        Spacer(Modifier.height(6.dp))
                        Button(
                            onClick = { showProgramWizard = true },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF56D8F8), contentColor = Color.Black),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth(0.82f)
                        ) {
                            Icon(Icons.Default.AutoAwesome, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Подобрать программу", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                        OutlinedButton(
                            onClick = { sendPrompt("Проанализируй мою последнюю тренировку") },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth(0.82f)
                        ) {
                            Text("Разбор последней тренировки", fontSize = 13.sp, color = KiloColors.TextPrimary)
                        }
                        OutlinedButton(
                            onClick = { sendPrompt("Какие мышцы я недогрузил на этой неделе?") },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth(0.82f)
                        ) {
                            Text("Что недогружено на неделе?", fontSize = 13.sp, color = KiloColors.TextPrimary)
                        }
                    }
                }
            }

            items(messages, key = { it.id }) { msg ->
                ChatBubble(
                    message = msg,
                    onApplyProposal = { proposal ->
                        scope.launch {
                            val existing = graph.db.exerciseDao().getAllExercises().toMutableList()
                            val items = proposal.exercises.mapIndexed { idx, ep ->
                                val match = ExerciseMatcher.findBestMatch(ep.name, existing)
                                val exId = if (match != null) match.id else {
                                    val created = ExerciseEntity(
                                        name = ep.name,
                                        equipment = inferEquipment(ep.name),
                                        instructions = "Добавлено ИИ-тренером KiloVex",
                                        isCustom = true
                                    )
                                    val newId = graph.db.exerciseDao().insertExercise(created)
                                    graph.db.exerciseDao().insertMuscleLinks(ExerciseMatcher.inferMuscleRefs(newId, ep.name))
                                    existing.add(created.copy(id = newId))
                                    newId
                                }
                                TemplateExerciseEntity(
                                    templateId = 0,
                                    exerciseId = exId,
                                    sortOrder = idx,
                                    targetSets = ep.sets,
                                    targetRepsMin = ep.repsMin,
                                    targetRepsMax = ep.repsMax,
                                    restSeconds = ep.restSeconds,
                                    targetWeightKg = ep.weightKg
                                )
                            }
                            graph.db.templateDao().saveTemplateWithExercises(
                                WorkoutTemplateEntity(name = proposal.name, description = proposal.description),
                                items
                            )
                            onMessageToast("План «${proposal.name}» сохранён!")
                        }
                    },
                    onApplyProgram = { prog ->
                        scope.launch {
                            val existing = graph.db.exerciseDao().getAllExercises().toMutableList()
                            val dayPayloads = prog.days.mapIndexed { dayIdx, day ->
                                val tpl = WorkoutTemplateEntity(
                                    name = day.name,
                                    description = day.description,
                                    programName = prog.programName,
                                    dayOrder = dayIdx
                                )
                                val items = day.exercises.mapIndexed { idx, ep ->
                                    val match = ExerciseMatcher.findBestMatch(ep.name, existing)
                                    val exId = if (match != null) match.id else {
                                        val created = ExerciseEntity(
                                            name = ep.name,
                                            equipment = inferEquipment(ep.name),
                                            instructions = "Добавлено ИИ-тренером KiloVex",
                                            isCustom = true
                                        )
                                        val newId = graph.db.exerciseDao().insertExercise(created)
                                        graph.db.exerciseDao().insertMuscleLinks(ExerciseMatcher.inferMuscleRefs(newId, ep.name))
                                        existing.add(created.copy(id = newId))
                                        newId
                                    }
                                    TemplateExerciseEntity(
                                        templateId = 0,
                                        exerciseId = exId,
                                        sortOrder = idx,
                                        targetSets = ep.sets,
                                        targetRepsMin = ep.repsMin,
                                        targetRepsMax = ep.repsMax,
                                        restSeconds = ep.restSeconds,
                                        targetWeightKg = ep.weightKg
                                    )
                                }
                                tpl to items
                            }
                            graph.db.templateDao().saveProgramDays(emptyList(), dayPayloads)
                            onMessageToast("Программа «${prog.programName}» сохранена (${prog.days.size} дн.)!")
                        }
                    }
                )
            }

            if (isStreaming) {
                item {
                    val hidingRawJson = GeminiClient.containsRawJsonDraft(streamingText)
                    val shownText = when {
                        hidingRawJson -> "Собираю программу тренировок..."
                        streamingText.isEmpty() -> "Думаю..."
                        else -> streamingText
                    }
                    ChatBubble(
                        message = ChatMessageEntity(
                            role = "model",
                            text = shownText,
                            timestamp = System.currentTimeMillis()
                        ),
                        isLoading = streamingText.isEmpty() || hidingRawJson,
                        onApplyProposal = {},
                        onApplyProgram = {}
                    )
                }
            }
        }

        // Attached photo preview
        attachedImageUri?.let { uri ->
            Box(modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)) {
                AsyncImage(
                    model = uri,
                    contentDescription = "Вложение",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(64.dp).clip(RoundedCornerShape(10.dp))
                )
                IconButton(
                    onClick = {
                        val removed = attachedImageUri
                        attachedImageUri = null
                        scope.launch { PhotoStore.delete(context, removed) }
                    },
                    modifier = Modifier.align(Alignment.TopEnd).size(22.dp).background(Color.Black.copy(alpha = 0.7f), RoundedCornerShape(11.dp))
                ) {
                    Icon(Icons.Default.Close, null, tint = Color.White, modifier = Modifier.size(14.dp))
                }
            }
        }

        // Clean Composer (with 1-tap AI Program Wizard wand + Stop while streaming)
        Surface(color = KiloColors.Surface) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                IconButton(onClick = { showProgramWizard = true }) {
                    Icon(Icons.Default.AutoAwesome, "Подобрать программу", tint = Color(0xFF56D8F8))
                }
                IconButton(onClick = { imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                    Icon(Icons.Default.AddPhotoAlternate, "Фото", tint = KiloColors.TextSecondary)
                }
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    placeholder = { Text("Спроси тренера...", fontSize = 13.sp) },
                    maxLines = 3,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                )
                if (isStreaming) {
                    IconButton(onClick = {
                        activeJob?.cancel()
                        activeJob = null
                        isStreaming = false
                        streamingText = ""
                    }) {
                        Icon(Icons.Default.Stop, "Остановить", tint = KiloColors.Crimson)
                    }
                } else {
                    IconButton(
                        enabled = input.isNotBlank(),
                        onClick = { sendPrompt(input) }
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.Send,
                            "Отправить",
                            tint = if (input.isNotBlank()) KiloColors.Crimson else KiloColors.TextMuted
                        )
                    }
                }
            }
        }
    }

    if (showContextDialog && contextPreview != null) {
        AlertDialog(
            onDismissRequest = { showContextDialog = false },
            containerColor = KiloColors.Card,
            title = { Text("Контекст для Gemini") },
            text = {
                Text(
                    contextPreview!!.text,
                    fontSize = 12.sp,
                    color = KiloColors.TextSecondary,
                    modifier = Modifier.height(340.dp).verticalScroll(rememberScrollState())
                )
            },
            confirmButton = {
                TextButton(onClick = { showContextDialog = false }) { Text("Закрыть") }
            }
        )
    }

    if (showProgramWizard) {
        AiProgramWizardDialog(
            onDismiss = { showProgramWizard = false },
            onGenerate = { prompt ->
                showProgramWizard = false
                sendPrompt(prompt)
            }
        )
    }
}

@Composable
private fun AiProgramWizardDialog(
    onDismiss: () -> Unit,
    onGenerate: (String) -> Unit
) {
    var goal by remember { mutableStateOf("Гипертрофия (рост мышц)") }
    var equipment by remember { mutableStateOf("Тренажёрный зал") }
    var days by remember { mutableStateOf(3) }
    var focus by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = KiloColors.Card,
        title = { Text("Подбор программы с ИИ") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text("Цель", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = KiloColors.TextSecondary)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Гипертрофия (рост мышц)", "Сила", "Похудение / рельеф", "Выносливость").forEach { g ->
                        androidx.compose.material3.FilterChip(selected = goal == g, onClick = { goal = g }, label = { Text(g, fontSize = 11.sp) })
                    }
                }
                Text("Инвентарь", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = KiloColors.TextSecondary)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Тренажёрный зал", "Только гантели", "Без инвентаря (дома)", "Гиря", "Резинки и турник").forEach { eq ->
                        androidx.compose.material3.FilterChip(selected = equipment == eq, onClick = { equipment = eq }, label = { Text(eq, fontSize = 11.sp) })
                    }
                }
                Text("Дней в неделю: $days", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = KiloColors.TextSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (1..5).forEach { d ->
                        androidx.compose.material3.FilterChip(selected = days == d, onClick = { days = d }, label = { Text("$d", fontSize = 12.sp) })
                    }
                }
                OutlinedTextField(
                    value = focus,
                    onValueChange = { focus = it },
                    label = { Text("Пожелания / акцент (напр. плечи, без приседа)") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val prompt = buildString {
                        if (days == 1) append("Составь одну тренировку (используй create_workout_template). ")
                        else append("Составь полноценную программу тренировок на $days дня/дней (используй create_workout_program). ")
                        append("Цель: $goal. Инвентарь: $equipment.")
                        if (focus.isNotBlank()) append(" Пожелания: ${focus.trim()}.")
                        append(" Используй понятные русские названия упражнений.")
                    }
                    onGenerate(prompt)
                }
            ) { Text("Собрать программу") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
        }
    )
}

@Composable
private fun ChatBubble(
    message: ChatMessageEntity,
    isLoading: Boolean = false,
    onApplyProposal: (AiTemplateProposal) -> Unit,
    onApplyProgram: (AiProgramProposal) -> Unit
) {
    val isUser = message.role == "user"
    // Fallback parser cleanly rescues even older Room messages containing raw fenced JSON
    val fallbackExtracted = remember(message.proposedTemplateJson, message.text, isUser) {
        if (!isUser && message.proposedTemplateJson == null && GeminiClient.containsRawJsonDraft(message.text)) {
            GeminiClient.extractProposalFromText(message.text)
        } else null
    }
    val displayText = fallbackExtracted?.cleanText ?: message.text
    val effectiveJson = message.proposedTemplateJson ?: fallbackExtracted?.proposalJson
    val programProposal = remember(effectiveJson) {
        effectiveJson?.let { AiProgramProposal.fromJson(it) }
    }
    val proposal = remember(effectiveJson, programProposal) {
        if (programProposal != null) null
        else effectiveJson?.let { AiTemplateProposal.fromJson(it) }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start
    ) {
        Surface(
            color = if (isUser) KiloColors.Crimson.copy(alpha = 0.25f) else KiloColors.Card,
            shape = RoundedCornerShape(
                topStart = 16.dp,
                topEnd = 16.dp,
                bottomStart = if (isUser) 16.dp else 4.dp,
                bottomEnd = if (isUser) 4.dp else 16.dp
            ),
            modifier = Modifier
                .widthIn(max = 310.dp)
                .border(1.dp, if (isUser) KiloColors.Crimson.copy(alpha = 0.5f) else KiloColors.Border, RoundedCornerShape(16.dp))
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                message.imageUri?.let { uri ->
                    AsyncImage(
                        model = uri,
                        contentDescription = "Фото",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxWidth().height(140.dp).clip(RoundedCornerShape(10.dp))
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (isLoading) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = KiloColors.Crimson)
                    }
                    Text(
                        text = renderSimpleMarkdown(displayText),
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        color = KiloColors.TextPrimary
                    )
                }
            }
        }

        programProposal?.let { prog ->
            Surface(
                color = KiloColors.CardElevated,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .padding(top = 6.dp)
                    .widthIn(max = 316.dp)
                    .border(1.dp, Color(0xFF56D8F8).copy(alpha = 0.65f), RoundedCornerShape(14.dp))
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Программа: ${prog.programName}", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFF56D8F8))
                    prog.days.forEachIndexed { idx, day ->
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            val dayTitle = if (day.name.trim().startsWith("День", ignoreCase = true)) {
                                day.name.trim()
                            } else {
                                "День ${idx + 1} · ${day.name.trim()}"
                            }
                            Text(dayTitle, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, color = Color.White)
                            day.exercises.forEach { e ->
                                val wTxt = if (e.weightKg > 0.0) " · ${TrainingMath.formatWeight(e.weightKg)} кг" else ""
                                Text("• ${e.name}: ${e.sets}×${e.repsMin}-${e.repsMax}$wTxt", fontSize = 11.sp, color = KiloColors.TextSecondary)
                            }
                        }
                    }
                    Button(
                        onClick = { onApplyProgram(prog) },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF56D8F8), contentColor = Color.Black),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Сохранить программу (${prog.days.size} дн.)", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        proposal?.let { p ->
            Surface(
                color = KiloColors.CardElevated,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .padding(top = 6.dp)
                    .widthIn(max = 310.dp)
                    .border(1.dp, KiloColors.Mint.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("📋 ${p.name}", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = KiloColors.Mint)
                    p.exercises.forEach { e ->
                        val wTxt = if (e.weightKg > 0.0) " · ${TrainingMath.formatWeight(e.weightKg)} кг" else ""
                        Text("• ${e.name}: ${e.sets}×${e.repsMin}-${e.repsMax}$wTxt (${e.restSeconds}с)", fontSize = 12.sp, color = KiloColors.TextSecondary)
                    }
                    Button(
                        onClick = { onApplyProposal(p) },
                        colors = ButtonDefaults.buttonColors(containerColor = KiloColors.Mint, contentColor = Color.Black),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Применить план", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

private fun inferEquipment(name: String): String {
    val low = name.lowercase()
    return when {
        low.contains("штанг") -> "Штанга"
        low.contains("гантел") -> "Гантели"
        low.contains("гир") -> "Гиря"
        low.contains("блок") || low.contains("кроссовер") || low.contains("канат") -> "Блок"
        low.contains("тренаж") || low.contains("смит") || low.contains("хаммер") -> "Тренажёр"
        low.contains("резин") || low.contains("эспандер") -> "Резинки"
        else -> "Свой вес"
    }
}

private fun renderSimpleMarkdown(text: String) = buildAnnotatedString {
    val lines = text.split('\n')
    lines.forEachIndexed { lineIdx, rawLine ->
        val trimmed = rawLine.trimStart()
        val isHeading = trimmed.startsWith("### ") || trimmed.startsWith("## ") || trimmed.startsWith("# ")
        val isBullet = trimmed.startsWith("* ") || trimmed.startsWith("- ")
        val content = when {
            trimmed.startsWith("### ") -> trimmed.removePrefix("### ")
            trimmed.startsWith("## ") -> trimmed.removePrefix("## ")
            trimmed.startsWith("# ") -> trimmed.removePrefix("# ")
            trimmed.startsWith("* ") -> "• " + trimmed.removePrefix("* ")
            trimmed.startsWith("- ") -> "• " + trimmed.removePrefix("- ")
            else -> rawLine
        }
        val segments = content.split("**")
        segments.forEachIndexed { idx, seg ->
            val bold = isHeading || idx % 2 == 1
            withStyle(
                SpanStyle(
                    fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
                    fontSize = if (isHeading) 15.sp else 14.sp,
                    color = if (isHeading || idx % 2 == 1) Color.White else KiloColors.TextPrimary
                )
            ) {
                append(seg)
            }
        }
        if (lineIdx < lines.lastIndex) append('\n')
    }
}
