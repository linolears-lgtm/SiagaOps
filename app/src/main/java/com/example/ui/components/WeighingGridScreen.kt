package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.local.DraftTicketEntity
import com.example.domain.Commodity
import com.example.domain.NotaMode
import com.example.domain.PendingTicket
import com.example.domain.WeighingCalculator
import com.example.ui.theme.LocalIndustrialPalette
import com.example.ui.theme.NumericTypography
import kotlinx.coroutines.delay

/**
 * Lightweight, minimal-recomposition weighing grid for Nota 30 (2 blocks x 15 cells)
 * and Nota 300 (10 paginated tabs x 30 cells).
 *
 * Column-major warehouse tally sheet order:
 * Row 1: #1  | #6  | #11
 * Row 2: #2  | #7  | #12
 * Row 3: #3  | #8  | #13
 * Row 4: #4  | #9  | #14
 * Row 5: #5  | #10 | #15
 * Sub  : Σ1-5| Σ6-10| Σ11-15
 *
 * Includes non-stop hands-free Indonesian voice input with TTS readback ("... lanjutkan"),
 * live RMS feedback bar, and voice commands ("hapus"/"ulang", "kosongkan", "selesai"/"stop").
 */
@Composable
fun WeighingGridScreen(
    mode: NotaMode,
    commodities: List<Commodity>,
    editingTicket: PendingTicket? = null,
    primaryActionLabel: String,
    isSubmitting: Boolean = false,
    onLoadDraft: suspend () -> DraftTicketEntity?,
    onSaveDraft: (editingId: String, depositor: String, commodityId: String, cells: List<String>) -> Unit,
    onClearDraft: () -> Unit,
    onCancelEdit: (() -> Unit)? = null,
    onSubmit: (depositorName: String, commodity: Commodity, weights: List<Double>) -> Unit
) {
    val palette = LocalIndustrialPalette.current
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current

    var depositorName by remember(mode, editingTicket?.id) {
        mutableStateOf(editingTicket?.depositorName.orEmpty())
    }
    var selectedCommodityId by remember(mode, editingTicket?.id, commodities) {
        mutableStateOf(
            editingTicket?.commodityId?.takeIf { id -> commodities.any { it.id == id } }
                ?: commodities.firstOrNull()?.id.orEmpty()
        )
    }
    val selectedCommodity by remember(selectedCommodityId, commodities) {
        derivedStateOf {
            commodities.firstOrNull { it.id == selectedCommodityId } ?: commodities.firstOrNull()
        }
    }

    // Isolated cell array of size 30 or 300 — editing cell i only updates index i
    val cells = remember(mode, editingTicket?.id) {
        mutableStateListOf<String>().apply {
            repeat(mode.maxCells) { idx ->
                val preset = editingTicket?.weights?.getOrNull(idx)
                add(if (preset != null && preset > 0.0) WeighingCalculator.formatCellDisplay(preset) else "")
            }
        }
    }

    var activeBlockTab by remember(mode, editingTicket?.id) { mutableIntStateOf(0) }
    var focusedCellIndex by remember(mode, editingTicket?.id) { mutableIntStateOf(0) }
    var dropdownExpanded by remember { mutableStateOf(false) }
    var lastVoiceUndoSnapshot by remember { mutableStateOf<List<Pair<Int, String>>>(emptyList()) }

    val voiceController = remember(mode, editingTicket?.id) {
        ContinuousVoiceController(
            context = context,
            onApplyNumbers = { numbers ->
                // Fill sequentially starting at focused empty cell (or next empty cell down the column)
                var startIdx = if (focusedCellIndex in cells.indices && cells[focusedCellIndex].isBlank()) {
                    focusedCellIndex
                } else {
                    val nextFromFocus = (focusedCellIndex until cells.size).firstOrNull { cells[it].isBlank() }
                    nextFromFocus ?: cells.indexOfFirst { it.isBlank() }
                }
                if (startIdx < 0) {
                    VoiceApplyOutcome(
                        filledNumbers = emptyList(),
                        isGridFull = true,
                        summaryMessage = "Semua kotak ${mode.label} sudah terisi penuh."
                    )
                } else {
                    val undoList = mutableListOf<Pair<Int, String>>()
                    val filled = mutableListOf<Double>()
                    for (num in numbers) {
                        if (startIdx >= cells.size) break
                        undoList.add(startIdx to cells[startIdx])
                        cells[startIdx] = WeighingCalculator.formatCellDisplay(num)
                        filled.add(num)
                        startIdx++
                    }
                    lastVoiceUndoSnapshot = undoList
                    val nextEmpty = (startIdx until cells.size).firstOrNull { cells[it].isBlank() }
                        ?: cells.indexOfFirst { it.isBlank() }
                    val isFull = nextEmpty < 0
                    val nextFocus = if (nextEmpty >= 0) nextEmpty else (startIdx - 1).coerceIn(0, cells.lastIndex)
                    focusedCellIndex = nextFocus
                    if (mode == NotaMode.NOTA_300) {
                        activeBlockTab = nextFocus / 30
                    }
                    val firstCellNo = (undoList.firstOrNull()?.first ?: 0) + 1
                    val lastCellNo = (undoList.lastOrNull()?.first ?: 0) + 1
                    val cellRange = if (firstCellNo == lastCellNo) "#$firstCellNo" else "#$firstCellNo–#$lastCellNo"
                    val formattedNums = filled.joinToString(", ") { WeighingCalculator.formatKg(it) }
                    VoiceApplyOutcome(
                        filledNumbers = filled,
                        isGridFull = isFull,
                        summaryMessage = "Masuk $cellRange: $formattedNums kg • Target berikut: #${focusedCellIndex + 1}"
                    )
                }
            },
            onUndoLast = {
                if (lastVoiceUndoSnapshot.isEmpty()) {
                    false
                } else {
                    val firstIdx = lastVoiceUndoSnapshot.first().first
                    lastVoiceUndoSnapshot.forEach { (idx, prev) ->
                        if (idx in cells.indices) cells[idx] = prev
                    }
                    focusedCellIndex = firstIdx.coerceIn(0, cells.lastIndex)
                    if (mode == NotaMode.NOTA_300) {
                        activeBlockTab = focusedCellIndex / 30
                    }
                    lastVoiceUndoSnapshot = emptyList()
                    true
                }
            },
            onClearFocused = {
                if (focusedCellIndex in cells.indices) {
                    lastVoiceUndoSnapshot = listOf(focusedCellIndex to cells[focusedCellIndex])
                    cells[focusedCellIndex] = ""
                }
            },
            onHapticTick = {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            }
        )
    }

    DisposableEffect(voiceController) {
        onDispose {
            voiceController.destroy()
        }
    }

    // Load saved local draft if not editing an existing pending ticket
    LaunchedEffect(mode, editingTicket?.id) {
        if (editingTicket == null) {
            val draft = onLoadDraft()
            if (draft != null) {
                depositorName = draft.depositorName
                if (draft.commodityId.isNotBlank() && commodities.any { it.id == draft.commodityId }) {
                    selectedCommodityId = draft.commodityId
                }
                val parsed = draft.weightsCsv.split(",")
                for (i in 0 until minOf(cells.size, parsed.size)) {
                    cells[i] = parsed[i]
                }
                val firstBlank = cells.indexOfFirst { it.isBlank() }
                if (firstBlank >= 0) {
                    focusedCellIndex = firstBlank
                }
            }
        }
    }

    // Debounced lightweight draft persistence
    val draftTrigger by remember {
        derivedStateOf {
            "$depositorName|$selectedCommodityId|${cells.count { it.isNotBlank() }}|${cells.joinToString(",")}"
        }
    }
    LaunchedEffect(draftTrigger) {
        if (editingTicket == null) {
            delay(500)
            onSaveDraft("", depositorName, selectedCommodityId, cells.toList())
        }
    }

    // Derived grand totals (recomputed cleanly without recomposing individual cells)
    val grandSummary by remember(selectedCommodity) {
        derivedStateOf {
            val threshold = selectedCommodity?.sackThresholdKg ?: 80.0
            val numeric = cells.map { WeighingCalculator.parseWeightInput(it) }
            WeighingCalculator.summarizeWeights(numeric, threshold)
        }
    }

    // Derived per-block summary for the active 30-cell page (Nota 300)
    val activeBlockSummary by remember(activeBlockTab, selectedCommodity) {
        derivedStateOf {
            val start = activeBlockTab * 30
            val end = minOf(start + 30, cells.size)
            val threshold = selectedCommodity?.sackThresholdKg ?: 80.0
            val sub = (start until end).map { WeighingCalculator.parseWeightInput(cells[it]) }
            WeighingCalculator.summarizeWeights(sub, threshold)
        }
    }

    val audioPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) voiceController.startNonStop()
    }

    val pageStart = if (mode == NotaMode.NOTA_300) activeBlockTab * 30 else 0
    val focusRequesters = remember(mode, activeBlockTab) { List(30) { FocusRequester() } }
    val accentColor = if (mode == NotaMode.NOTA_300) palette.teal else palette.emerald
    val animatedRms by animateFloatAsState(
        targetValue = if (voiceController.voicePhase == VoicePhase.LISTENING) voiceController.rmsLevel else 0.15f,
        animationSpec = tween(durationMillis = 120),
        label = "voice_rms_bar"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Editing Banner if modifying a PENDING ticket
        if (editingTicket != null) {
            Surface(
                color = palette.amberContainer,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, palette.amber)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Mengedit Nota PENDING • ${editingTicket.depositorName}",
                        style = MaterialTheme.typography.titleSmall,
                        color = palette.amberBright,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (onCancelEdit != null) {
                        OutlinedButton(
                            onClick = onCancelEdit,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            border = BorderStroke(1.dp, palette.amber)
                        ) {
                            Text("Batal Edit", color = palette.amberBright, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }

        // Top Summary Readout Strip (Bruto, Karung, Terisi)
        Surface(
            color = palette.surfaceLow,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, palette.border)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "TOTAL BRUTO (${mode.label.uppercase()})",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "${WeighingCalculator.formatKg(grandSummary.totalBrutoKg)} kg",
                        style = NumericTypography.heroWeight,
                        color = accentColor
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MetricPill(
                        label = "KARUNG",
                        value = "${grandSummary.totalSacks}",
                        accent = palette.amberBright,
                        container = palette.amberContainer
                    )
                    MetricPill(
                        label = "TERISI",
                        value = "${grandSummary.filledCount}/${mode.maxCells}",
                        accent = palette.tealBright,
                        container = palette.tealContainer
                    )
                }
            }
        }

        // Header Inputs: Nama/Penyetor (free text) & Jenis Barang (locked dropdown from Admin)
        Surface(
            color = palette.surfaceLow,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, palette.border)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = depositorName,
                    onValueChange = { depositorName = it.take(100) },
                    label = { Text("Nama / Penyetor (Teks Bebas)") },
                    placeholder = { Text("Contoh: Pak Ahmad / Blok Timur") },
                    leadingIcon = { Icon(Icons.Default.Person, contentDescription = "Penyetor") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .bringIntoViewOnFocus(72.dp)
                        .testTag("depositor_name_input"),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = accentColor,
                        unfocusedBorderColor = palette.border
                    )
                )

                // Locked Commodity Dropdown (Admin-configured only)
                Box(modifier = Modifier.fillMaxWidth()) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 54.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { dropdownExpanded = true }
                            .testTag("commodity_dropdown"),
                        color = palette.surfaceMid,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, palette.borderStrong)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    Icons.Default.Inventory2,
                                    contentDescription = "Jenis Barang",
                                    tint = palette.amberBright
                                )
                                Column {
                                    Text(
                                        text = selectedCommodity?.name ?: "Pilih Jenis Barang",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    val th = selectedCommodity?.sackThresholdKg ?: 80.0
                                    Text(
                                        text = "Batas 1 karung: ≤ ${WeighingCalculator.formatKg(th)} kg (> ${WeighingCalculator.formatKg(th)} kg = 2 karung)",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Icon(
                                Icons.Default.ArrowDropDown,
                                contentDescription = "Pilih Barang",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = dropdownExpanded,
                        onDismissRequest = { dropdownExpanded = false },
                        modifier = Modifier
                            .background(palette.surfaceHigh)
                            .heightIn(max = 340.dp)
                    ) {
                        commodities.forEach { item ->
                            DropdownMenuItem(
                                text = {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = item.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = if (item.id == selectedCommodityId) palette.emeraldBright else MaterialTheme.colorScheme.onSurface
                                        )
                                        Spacer(Modifier.width(12.dp))
                                        Text(
                                            text = "≤${WeighingCalculator.formatKg(item.sackThresholdKg)} kg",
                                            style = NumericTypography.badgeValue,
                                            color = palette.amberBright
                                        )
                                    }
                                },
                                onClick = {
                                    selectedCommodityId = item.id
                                    dropdownExpanded = false
                                }
                            )
                        }
                    }
                }
            }
        }

        // Non-Stop Voice Activation & Utility Action Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                onClick = {
                    if (voiceController.isVoiceModeActive) {
                        voiceController.stopNonStop(spokenFarewell = false)
                    } else {
                        val granted = ContextCompat.checkSelfPermission(
                            context, Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED
                        if (granted) voiceController.startNonStop()
                        else audioPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 50.dp)
                    .testTag("voice_input_button"),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (voiceController.isVoiceModeActive) palette.coral else palette.tealContainer,
                    contentColor = if (voiceController.isVoiceModeActive) MaterialTheme.colorScheme.onError else palette.tealBright
                ),
                border = BorderStroke(
                    1.5.dp,
                    if (voiceController.isVoiceModeActive) palette.coralBright else palette.teal
                )
            ) {
                Icon(
                    imageVector = if (voiceController.isVoiceModeActive) Icons.Default.MicOff else Icons.Default.Mic,
                    contentDescription = "Suara Non-Stop"
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (voiceController.isVoiceModeActive) "Stop Suara Non-Stop" else "Suara Non-Stop (TTS)",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
            }

            if (lastVoiceUndoSnapshot.isNotEmpty()) {
                FilledTonalButton(
                    onClick = {
                        val firstIdx = lastVoiceUndoSnapshot.first().first
                        lastVoiceUndoSnapshot.forEach { (idx, prev) ->
                            if (idx in cells.indices) cells[idx] = prev
                        }
                        focusedCellIndex = firstIdx.coerceIn(0, cells.lastIndex)
                        if (mode == NotaMode.NOTA_300) activeBlockTab = focusedCellIndex / 30
                        lastVoiceUndoSnapshot = emptyList()
                    },
                    modifier = Modifier.heightIn(min = 50.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = palette.amberContainer,
                        contentColor = palette.amberBright
                    )
                ) {
                    Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo Suara", modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Undo")
                }
            }

            OutlinedButton(
                onClick = {
                    if (voiceController.isVoiceModeActive) voiceController.stopNonStop(spokenFarewell = false)
                    for (i in cells.indices) cells[i] = ""
                    depositorName = ""
                    lastVoiceUndoSnapshot = emptyList()
                    voiceController.clearFeedback()
                    focusedCellIndex = 0
                    activeBlockTab = 0
                    onClearDraft()
                },
                modifier = Modifier
                    .heightIn(min = 50.dp)
                    .testTag("clear_grid_button"),
                border = BorderStroke(1.dp, palette.borderStrong),
                contentPadding = PaddingValues(horizontal = 12.dp)
            ) {
                Icon(Icons.Default.DeleteSweep, contentDescription = "Bersihkan", tint = palette.coralBright)
            }
        }

        // Live Hands-Free Voice HUD (Active wave meter, target cell indicator, phase badge & transcript)
        AnimatedVisibility(visible = voiceController.isVoiceModeActive || !voiceController.feedbackText.isNullOrBlank()) {
            val isSpeaking = voiceController.voicePhase == VoicePhase.SPEAKING
            val hudColor = when {
                isSpeaking -> palette.amberContainer
                voiceController.isVoiceModeActive -> palette.emeraldContainer.copy(alpha = 0.72f)
                else -> palette.tealContainer.copy(alpha = 0.65f)
            }
            val hudBorder = when {
                isSpeaking -> palette.amber
                voiceController.isVoiceModeActive -> palette.emerald
                else -> palette.teal
            }
            val hudTextColor = when {
                isSpeaking -> palette.amberBright
                voiceController.isVoiceModeActive -> palette.emeraldBright
                else -> palette.tealBright
            }

            Surface(
                color = hudColor,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, hudBorder)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(hudTextColor)
                            )
                            Icon(
                                imageVector = if (isSpeaking) Icons.Default.RecordVoiceOver else Icons.Default.GraphicEq,
                                contentDescription = null,
                                tint = hudTextColor,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = when (voiceController.voicePhase) {
                                    VoicePhase.LISTENING -> "MENDENGARKAN NON-STOP"
                                    VoicePhase.SPEAKING -> "MEMBACA ULANG → LANJUTKAN"
                                    VoicePhase.IDLE -> "STATUS SUARA"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = hudTextColor
                            )
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.background.copy(alpha = 0.5f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = "Target #${focusedCellIndex + 1}",
                                style = NumericTypography.badgeValue,
                                color = hudTextColor,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }

                    if (voiceController.isVoiceModeActive) {
                        // Live sound-level bar
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(MaterialTheme.colorScheme.background.copy(alpha = 0.45f))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(animatedRms.coerceIn(0.06f, 1f))
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(hudTextColor)
                            )
                        }
                    }

                    Text(
                        text = voiceController.feedbackText.orEmpty().ifBlank {
                            "Ucapkan angka timbangan (cth: '52 koma 5'), 'hapus', atau 'selesai'."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        // Nota 300 Paginated Block Tabs (10 lightweight tabs x 30 cells)
        if (mode == NotaMode.NOTA_300) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    for (tab in 0 until 10) {
                        val start = tab * 30
                        val filledInTab = (start until start + 30).count {
                            WeighingCalculator.parseWeightInput(cells[it]) > 0.0
                        }
                        val selected = tab == activeBlockTab
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { activeBlockTab = tab }
                                .heightIn(min = 48.dp)
                                .testTag("nota300_tab_$tab"),
                            color = if (selected) palette.teal else palette.surfaceMid,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(
                                1.dp,
                                if (selected) palette.tealBright else if (filledInTab > 0) palette.amber else palette.border
                            )
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = "Blok ${tab + 1}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (selected) MaterialTheme.colorScheme.onTertiary else MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "${start + 1}-${start + 30}" + if (filledInTab > 0) " ($filledInTab)" else "",
                                    style = NumericTypography.badgeValue,
                                    color = if (selected) MaterialTheme.colorScheme.onTertiary else palette.amberBright
                                )
                            }
                        }
                    }
                }

                // Active Block Subtotal Bar
                Surface(
                    color = palette.surfaceMid,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, palette.teal.copy(alpha = 0.5f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Subtotal Blok ${activeBlockTab + 1} (#${pageStart + 1}–#${pageStart + 30})",
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.tealBright
                        )
                        Text(
                            text = "${WeighingCalculator.formatKg(activeBlockSummary.totalBrutoKg)} kg • ${activeBlockSummary.totalSacks} krg",
                            style = NumericTypography.cellValue,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        // 2 Sub-Blocks of 15 cells rendered in COLUMN-MAJOR order (5 rows x 3 cols):
        // Row 0: #1, #6, #11 | Row 1: #2, #7, #12 | ... | Row 4: #5, #10, #15
        // Immediately followed by per-column Subtotal cells directly beneath #5, #10, #15!
        val thresholdKg = selectedCommodity?.sackThresholdKg ?: 80.0
        for (subBlock in 0 until 2) {
            val subStart = pageStart + subBlock * 15
            val subBlockSummary by remember(subStart, thresholdKg) {
                derivedStateOf {
                    val vals = (subStart until subStart + 15).map { WeighingCalculator.parseWeightInput(cells[it]) }
                    WeighingCalculator.summarizeWeights(vals, thresholdKg)
                }
            }

            Surface(
                color = palette.surfaceLow,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, palette.border)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "KOTAK #${subStart + 1} – #${subStart + 15}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "TOTAL ${WeighingCalculator.formatKg(subBlockSummary.totalBrutoKg)} kg (${subBlockSummary.totalSacks} krg)",
                            style = NumericTypography.badgeValue,
                            color = accentColor
                        )
                    }

                    HorizontalDivider(color = palette.border)

                    // 5 rows x 3 columns (Column-Major: col 0 = 1..5, col 1 = 6..10, col 2 = 11..15)
                    for (row in 0 until 5) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            for (col in 0 until 3) {
                                val localIdx = subBlock * 15 + col * 5 + row
                                val globalIdx = pageStart + localIdx
                                WeighingCellItem(
                                    indexNumber = globalIdx + 1,
                                    value = cells[globalIdx],
                                    sackThresholdKg = thresholdKg,
                                    isFocused = focusedCellIndex == globalIdx,
                                    accentColor = accentColor,
                                    focusRequester = focusRequesters[localIdx],
                                    onFocused = { focusedCellIndex = globalIdx },
                                    onValueChange = { raw ->
                                        cells[globalIdx] = WeighingCalculator.sanitizeDecimalText(raw)
                                    },
                                    onNext = {
                                        val nextLocal = localIdx + 1
                                        if (nextLocal < 30) {
                                            focusRequesters[nextLocal].requestFocus()
                                        } else if (mode == NotaMode.NOTA_300 && activeBlockTab < 9) {
                                            activeBlockTab++
                                            focusedCellIndex = activeBlockTab * 30
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    // Per-Column Subtotal Row directly underneath #5, #10, #15 (and #20, #25, #30, etc.)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        for (col in 0 until 3) {
                            val colStartGlobal = subStart + col * 5
                            val colSummary by remember(colStartGlobal, thresholdKg) {
                                derivedStateOf {
                                    val vals = (colStartGlobal until colStartGlobal + 5)
                                        .map { WeighingCalculator.parseWeightInput(cells[it]) }
                                    WeighingCalculator.summarizeWeights(vals, thresholdKg)
                                }
                            }
                            ColumnSubtotalBox(
                                rangeLabel = "SUB ${colStartGlobal + 1}–${colStartGlobal + 5}",
                                totalKg = colSummary.totalBrutoKg,
                                sacks = colSummary.totalSacks,
                                accentColor = accentColor,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("col_subtotal_${colStartGlobal + 1}_${colStartGlobal + 5}")
                            )
                        }
                    }
                }
            }
        }

        // Primary Submit Action Button
        val canSubmit = depositorName.isNotBlank() && grandSummary.filledCount > 0 && selectedCommodity != null && !isSubmitting
        Button(
            onClick = {
                if (voiceController.isVoiceModeActive) voiceController.stopNonStop(spokenFarewell = false)
                val comm = selectedCommodity ?: return@Button
                val numeric = cells.map { WeighingCalculator.parseWeightInput(it) }.filter { it > 0.0 }
                onSubmit(depositorName.trim(), comm, numeric)
            },
            enabled = canSubmit,
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .testTag("submit_weighing_button"),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = palette.emerald,
                contentColor = MaterialTheme.colorScheme.onPrimary
            )
        ) {
            Icon(
                imageVector = if (editingTicket != null) Icons.Default.CheckCircle else Icons.AutoMirrored.Filled.Send,
                contentDescription = primaryActionLabel
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = if (isSubmitting) "Mengirim..." else "$primaryActionLabel (${WeighingCalculator.formatKg(grandSummary.totalBrutoKg)} kg • ${grandSummary.totalSacks} Krg)",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }

        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun ColumnSubtotalBox(
    rangeLabel: String,
    totalKg: Double,
    sacks: Int,
    accentColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    val palette = LocalIndustrialPalette.current
    val hasWeight = totalKg > 0.0
    Surface(
        modifier = modifier,
        color = if (hasWeight) palette.surfaceHigh else palette.surfaceMid.copy(alpha = 0.7f),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(
            width = 1.dp,
            color = if (hasWeight) accentColor.copy(alpha = 0.75f) else palette.border
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = rangeLabel,
                    style = NumericTypography.badgeValue,
                    color = palette.textMuted,
                    maxLines = 1
                )
                if (sacks > 0) {
                    Text(
                        text = "${sacks}k",
                        style = NumericTypography.badgeValue,
                        color = palette.amberBright,
                        maxLines = 1
                    )
                }
            }
            Text(
                text = "${WeighingCalculator.formatKg(totalKg)} kg",
                style = NumericTypography.cellValue,
                fontWeight = FontWeight.Bold,
                color = if (hasWeight) accentColor else palette.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun MetricPill(
    label: String,
    value: String,
    accent: androidx.compose.ui.graphics.Color,
    container: androidx.compose.ui.graphics.Color
) {
    Surface(
        color = container,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.5f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(text = label, style = MaterialTheme.typography.labelSmall, color = accent)
            Text(text = value, style = NumericTypography.totalWeight, color = accent)
        }
    }
}

@Composable
private fun WeighingCellItem(
    indexNumber: Int,
    value: String,
    sackThresholdKg: Double,
    isFocused: Boolean,
    accentColor: androidx.compose.ui.graphics.Color,
    focusRequester: FocusRequester,
    onFocused: () -> Unit,
    onValueChange: (String) -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalIndustrialPalette.current
    val parsed = WeighingCalculator.parseWeightInput(value)
    val isTwoSacks = parsed > sackThresholdKg
    val borderColor = when {
        isFocused -> accentColor
        isTwoSacks -> palette.amber
        parsed > 0.0 -> palette.borderStrong
        else -> palette.border
    }

    Box(
        modifier = modifier
            .bringIntoViewOnFocus(84.dp)
            .heightIn(min = 50.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (parsed > 0.0) palette.surfaceMid else palette.surfaceLow)
            .border(
                width = if (isFocused || isTwoSacks) 1.5.dp else 1.dp,
                color = borderColor,
                shape = RoundedCornerShape(10.dp)
            )
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "#$indexNumber",
                    style = NumericTypography.badgeValue,
                    color = if (isFocused) accentColor else palette.textMuted
                )
                if (isTwoSacks) {
                    Text(
                        text = "2 KRG",
                        style = NumericTypography.badgeValue,
                        color = palette.amberBright
                    )
                }
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = NumericTypography.cellValue.copy(
                    color = if (isTwoSacks) palette.amberBright else MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.End
                ),
                cursorBrush = SolidColor(accentColor),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Decimal,
                    imeAction = ImeAction.Next
                ),
                keyboardActions = KeyboardActions(onNext = { onNext() }),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester)
                    .onFocusChanged { if (it.isFocused) onFocused() }
                    .testTag("weight_cell_$indexNumber"),
                decorationBox = { inner ->
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.CenterEnd
                    ) {
                        if (value.isEmpty()) {
                            Text(
                                text = "0.0",
                                style = NumericTypography.cellValue,
                                color = palette.textMuted.copy(alpha = 0.45f)
                            )
                        }
                        inner()
                    }
                }
            )
        }
    }
}
