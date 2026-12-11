package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.LanAlert
import com.example.domain.NotaMode
import com.example.domain.PendingTicket
import com.example.domain.WeighingCalculator
import com.example.ui.components.WeighingGridScreen
import com.example.ui.components.rememberIsKeyboardVisible
import com.example.ui.theme.LocalIndustrialPalette
import com.example.ui.theme.NumericTypography
import com.example.viewmodel.TimbangViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Strictly locked distraction-free Employee workspace:
 * ONLY 3 views — Nota 30, Nota 300, and My Pending Queue (auto-cleared upon Admin Approve).
 * Includes un-dismissible full-screen LAN/Firestore interrupt alert overlay.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EmployeeShellScreen(
    viewModel: TimbangViewModel,
    onSignOut: () -> Unit
) {
    val palette = LocalIndustrialPalette.current
    val context = LocalContext.current

    val session by viewModel.sessionConfig.collectAsStateWithLifecycle()
    val commodities by viewModel.commodities.collectAsStateWithLifecycle()
    val pendingTickets by viewModel.pendingTickets.collectAsStateWithLifecycle()
    val activeAlert by viewModel.activeInterruptAlert.collectAsStateWithLifecycle()
    val activeQuietOrder by viewModel.activeQuietOrderView.collectAsStateWithLifecycle()
    val recentOrders by viewModel.employeeRecentOrders.collectAsStateWithLifecycle()
    val isRevoked by viewModel.isDeviceRevoked.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val statusMsg by viewModel.statusMessage.collectAsStateWithLifecycle()

    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Nota 30, 1 = Nota 300, 2 = Antrean Saya
    var editingTicket by remember { mutableStateOf<PendingTicket?>(null) }
    var showSignOutConfirm by remember { mutableStateOf(false) }
    var showRecentOrdersDialog by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    // Request POST_NOTIFICATIONS runtime permission on Android 13+ for high-priority LAN alerts
    val notifPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context, Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    LaunchedEffect(statusMsg) {
        statusMsg?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearStatus()
        }
    }

    // If editing ticket was just approved/deleted by Admin in real time, clear editing state
    LaunchedEffect(pendingTickets, editingTicket?.id) {
        val editId = editingTicket?.id
        if (editId != null && pendingTickets.none { it.id == editId }) {
            editingTicket = null
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        if (isRevoked) {
            RevokedDeviceNotice(
                workspaceName = session.workspaceName,
                onSignOut = onSignOut
            )
        } else {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                topBar = {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = palette.surfaceLow,
                            titleContentColor = MaterialTheme.colorScheme.onSurface
                        ),
                        title = {
                            Column {
                                Text(
                                    text = session.workspaceName.ifBlank { "Timbang Gudang" },
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "MODE KARYAWAN • ${session.deviceLabel.ifBlank { "Perangkat Timbang" }}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.tealBright
                                )
                            }
                        },
                        actions = {
                            if (recentOrders.isNotEmpty()) {
                                OutlinedButton(
                                    onClick = { showRecentOrdersDialog = true },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    border = BorderStroke(1.dp, palette.teal),
                                    modifier = Modifier
                                        .padding(end = 4.dp)
                                        .testTag("employee_recent_orders_button")
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.ReceiptLong,
                                        contentDescription = "Order Masuk",
                                        tint = palette.tealBright,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = "Order (${recentOrders.size})",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = palette.tealBright
                                    )
                                }
                            }
                            IconButton(
                                onClick = { showSignOutConfirm = true },
                                modifier = Modifier.testTag("employee_logout_button")
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.Logout,
                                    contentDescription = "Keluar Mode Karyawan",
                                    tint = palette.coralBright
                                )
                            }
                        }
                    )
                },
                bottomBar = {
                    val isKeyboardVisible = rememberIsKeyboardVisible()
                    if (!isKeyboardVisible) {
                        NavigationBar(
                            containerColor = palette.surfaceLow,
                            windowInsets = WindowInsets.navigationBars
                        ) {
                            NavigationBarItem(
                                selected = selectedTab == 0,
                                onClick = { selectedTab = 0 },
                                icon = { Icon(Icons.Default.GridView, contentDescription = "Nota 30") },
                                label = { Text("Nota 30") },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = palette.emeraldBright,
                                    selectedTextColor = palette.emeraldBright,
                                    indicatorColor = palette.emeraldContainer
                                ),
                                modifier = Modifier.testTag("emp_tab_nota30")
                            )
                            NavigationBarItem(
                                selected = selectedTab == 1,
                                onClick = { selectedTab = 1 },
                                icon = { Icon(Icons.Default.TableChart, contentDescription = "Nota 300") },
                                label = { Text("Nota 300") },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = palette.tealBright,
                                    selectedTextColor = palette.tealBright,
                                    indicatorColor = palette.tealContainer
                                ),
                                modifier = Modifier.testTag("emp_tab_nota300")
                            )
                            NavigationBarItem(
                                selected = selectedTab == 2,
                                onClick = { selectedTab = 2 },
                                icon = {
                                    BadgedBox(
                                        badge = {
                                            if (pendingTickets.isNotEmpty()) {
                                                Badge(containerColor = palette.amber, contentColor = MaterialTheme.colorScheme.onSecondary) {
                                                    Text("${pendingTickets.size}", style = NumericTypography.badgeValue)
                                                }
                                            }
                                        }
                                    ) {
                                        Icon(Icons.Default.HourglassTop, contentDescription = "Pending Saya")
                                    }
                                },
                                label = { Text("Pending") },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = palette.amberBright,
                                    selectedTextColor = palette.amberBright,
                                    indicatorColor = palette.amberContainer
                                ),
                                modifier = Modifier.testTag("emp_tab_pending")
                            )
                        }
                    }
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .consumeWindowInsets(innerPadding)
                        .imePadding()
                ) {
                    when (selectedTab) {
                        0 -> {
                            val activeEdit = editingTicket?.takeIf { it.mode == NotaMode.NOTA_30 }
                            WeighingGridScreen(
                                mode = NotaMode.NOTA_30,
                                commodities = commodities,
                                editingTicket = activeEdit,
                                primaryActionLabel = if (activeEdit != null) "Simpan Edit ke Admin" else "Kirim ke Admin",
                                isSubmitting = isBusy,
                                onLoadDraft = { viewModel.loadDraft(NotaMode.NOTA_30) },
                                onSaveDraft = { id, dep, commId, cells ->
                                    viewModel.saveDraft(NotaMode.NOTA_30, id, dep, commId, cells)
                                },
                                onClearDraft = { viewModel.clearDraft(NotaMode.NOTA_30) },
                                onCancelEdit = { editingTicket = null },
                                onSubmit = { depositor, comm, weights ->
                                    viewModel.submitEmployeePendingTicket(
                                        editingTicketId = activeEdit?.id,
                                        depositorName = depositor,
                                        commodity = comm,
                                        mode = NotaMode.NOTA_30,
                                        weights = weights,
                                        onSuccess = {
                                            editingTicket = null
                                            selectedTab = 2
                                        }
                                    )
                                }
                            )
                        }
                        1 -> {
                            val activeEdit = editingTicket?.takeIf { it.mode == NotaMode.NOTA_300 }
                            WeighingGridScreen(
                                mode = NotaMode.NOTA_300,
                                commodities = commodities,
                                editingTicket = activeEdit,
                                primaryActionLabel = if (activeEdit != null) "Simpan Edit ke Admin" else "Kirim ke Admin",
                                isSubmitting = isBusy,
                                onLoadDraft = { viewModel.loadDraft(NotaMode.NOTA_300) },
                                onSaveDraft = { id, dep, commId, cells ->
                                    viewModel.saveDraft(NotaMode.NOTA_300, id, dep, commId, cells)
                                },
                                onClearDraft = { viewModel.clearDraft(NotaMode.NOTA_300) },
                                onCancelEdit = { editingTicket = null },
                                onSubmit = { depositor, comm, weights ->
                                    viewModel.submitEmployeePendingTicket(
                                        editingTicketId = activeEdit?.id,
                                        depositorName = depositor,
                                        commodity = comm,
                                        mode = NotaMode.NOTA_300,
                                        weights = weights,
                                        onSuccess = {
                                            editingTicket = null
                                            selectedTab = 2
                                        }
                                    )
                                }
                            )
                        }
                        2 -> {
                            EmployeePendingHistoryList(
                                tickets = pendingTickets,
                                onEdit = { ticket ->
                                    editingTicket = ticket
                                    selectedTab = if (ticket.mode == NotaMode.NOTA_300) 1 else 0
                                },
                                onCancel = { ticket ->
                                    viewModel.cancelPendingTicket(ticket.id)
                                }
                            )
                        }
                    }
                }
            }
        }

        // QUIET ORDER CHECKLIST & ZOOMABLE IMAGE VIEWER (Shown silently AFTER tapping "Siap")
        if (activeAlert == null && activeQuietOrder != null) {
            EmployeeOrderViewerOverlay(
                order = activeQuietOrder!!,
                onToggleItem = { itemId ->
                    viewModel.toggleOrderChecklistItem(activeQuietOrder!!.id, itemId)
                },
                onClose = { viewModel.closeQuietOrder() }
            )
        }

        // FULL-SCREEN INTERRUPT OVERLAY (Blocks all weighing & hardware Back until "Siap")
        activeAlert?.let { alert ->
            FullScreenInterruptOverlay(
                alert = alert,
                onAcknowledge = { viewModel.acknowledgeActiveAlert() }
            )
        }
    }

    if (showRecentOrdersDialog && recentOrders.isNotEmpty()) {
        EmployeeRecentOrdersDialog(
            orders = recentOrders,
            onSelectOrder = { ord -> viewModel.openQuietOrder(ord) },
            onDismiss = { showRecentOrdersDialog = false }
        )
    }

    if (showSignOutConfirm) {
        AlertDialog(
            onDismissRequest = { showSignOutConfirm = false },
            containerColor = palette.surfaceMid,
            title = { Text("Keluar dari Mode Karyawan?") },
            text = { Text("Perangkat akan terputus dari ruang kerja ${session.workspaceName} dan kembali ke layar awal.") },
            confirmButton = {
                Button(
                    onClick = {
                        showSignOutConfirm = false
                        onSignOut()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.coral)
                ) {
                    Text("Keluar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSignOutConfirm = false }) {
                    Text("Batal")
                }
            }
        )
    }
}

@Composable
private fun EmployeePendingHistoryList(
    tickets: List<PendingTicket>,
    onEdit: (PendingTicket) -> Unit,
    onCancel: (PendingTicket) -> Unit
) {
    val palette = LocalIndustrialPalette.current
    val timeFmt = remember { SimpleDateFormat("dd MMM, HH:mm", Locale.forLanguageTag("id-ID")) }
    var ticketToDelete by remember { mutableStateOf<PendingTicket?>(null) }

    if (tickets.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(28.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    Icons.Default.HourglassTop,
                    contentDescription = "Antrean Kosong",
                    tint = palette.amberBright,
                    modifier = Modifier.size(56.dp)
                )
                Text(
                    text = "Belum Ada Nota PENDING",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Hanya nota yang belum di-approve Admin yang muncul di sini. Begitu Admin menekan Approve, nota akan otomatis terhapus dari perangkat ini.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Surface(
                color = palette.amberContainer.copy(alpha = 0.5f),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, palette.amber.copy(alpha = 0.6f))
            ) {
                Text(
                    text = "Menampilkan ${tickets.size} nota berstatus PENDING (Belum Approve). Anda masih dapat mengedit atau membatalkan sebelum disetujui Admin.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.amberBright,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp)
                )
            }
        }

        items(tickets, key = { it.id }) { ticket ->
            Surface(
                color = palette.surfaceLow,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, palette.border)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = ticket.depositorName,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${ticket.commodityName} • ${ticket.mode.label} • ${timeFmt.format(Date(ticket.updatedAtMillis))}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            color = palette.amberContainer,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, palette.amber)
                        ) {
                            Text(
                                text = "PENDING",
                                style = NumericTypography.badgeValue,
                                color = palette.amberBright,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${WeighingCalculator.formatKg(ticket.totalBrutoKg)} kg",
                            style = NumericTypography.totalWeight,
                            color = palette.emeraldBright
                        )
                        Text(
                            text = "${ticket.totalSacks} karung (${ticket.weights.size} kotak)",
                            style = NumericTypography.cellValue,
                            color = palette.amberBright
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onEdit(ticket) },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("edit_pending_${ticket.id}"),
                            border = BorderStroke(1.dp, palette.teal)
                        ) {
                            Icon(Icons.Default.Edit, contentDescription = "Edit", tint = palette.tealBright, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Buka / Edit", color = palette.tealBright)
                        }
                        OutlinedButton(
                            onClick = { ticketToDelete = ticket },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("cancel_pending_${ticket.id}"),
                            border = BorderStroke(1.dp, palette.coral)
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = "Batalkan", tint = palette.coralBright, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Batalkan", color = palette.coralBright)
                        }
                    }
                }
            }
        }
    }

    ticketToDelete?.let { t ->
        AlertDialog(
            onDismissRequest = { ticketToDelete = null },
            containerColor = palette.surfaceMid,
            title = { Text("Batalkan Nota Pending?") },
            text = { Text("Nota ${t.depositorName} (${t.commodityName} • ${WeighingCalculator.formatKg(t.totalBrutoKg)} kg) akan dihapus dari antrean Admin.") },
            confirmButton = {
                Button(
                    onClick = {
                        onCancel(t)
                        ticketToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.coral)
                ) {
                    Text("Ya, Batalkan")
                }
            },
            dismissButton = {
                TextButton(onClick = { ticketToDelete = null }) { Text("Tutup") }
            }
        )
    }
}

@Composable
private fun FullScreenInterruptOverlay(
    alert: LanAlert,
    onAcknowledge: () -> Unit
) {
    val palette = LocalIndustrialPalette.current
    // Block back button until Karyawan explicitly taps "Siap / Mengerti"
    BackHandler(enabled = true) {}

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.coralContainer)
            .statusBarsPadding()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = MaterialTheme.colorScheme.background,
            shape = RoundedCornerShape(24.dp),
            border = BorderStroke(3.dp, palette.coral),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                Surface(
                    color = palette.coral,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.size(72.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Default.NotificationsActive,
                            contentDescription = "Peringatan Admin",
                            tint = MaterialTheme.colorScheme.onError,
                            modifier = Modifier.size(42.dp)
                        )
                    }
                }

                Text(
                    text = if (alert.isOrderInvoice) "ORDER / NOTA BARU DARI ADMIN" else "PERINGATAN LAYAR DARI ADMIN",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = palette.coralBright,
                    textAlign = TextAlign.Center
                )

                Surface(
                    color = palette.coralContainer.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.5.dp, palette.coralBright),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (alert.isOrderInvoice) {
                            if (alert.recipientName.isNotBlank()) {
                                Text(
                                    text = alert.recipientName,
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.Center
                                )
                            }
                            if (alert.invoiceNumber.isNotBlank() || alert.checklistItems.isNotEmpty()) {
                                val badgeInfo = buildString {
                                    if (alert.invoiceNumber.isNotBlank()) append("No. ${alert.invoiceNumber}")
                                    if (alert.checklistItems.isNotEmpty()) {
                                        if (isNotEmpty()) append(" • ")
                                        append("${alert.checklistItems.size} Barang")
                                    }
                                }
                                Surface(
                                    color = palette.amberContainer,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, palette.amber)
                                ) {
                                    Text(
                                        text = badgeInfo,
                                        style = NumericTypography.cellValue,
                                        color = palette.amberBright,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                    )
                                }
                            }
                            Text(
                                text = alert.message,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = "Tekan SIAP di bawah untuk mematikan alarm & membuka daftar barang / gambar nota.",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.amberBright,
                                textAlign = TextAlign.Center
                            )
                        } else {
                            Text(
                                text = alert.message,
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Campaign, contentDescription = null, tint = palette.amberBright, modifier = Modifier.size(18.dp))
                    Text(
                        text = "Dari: ${alert.senderName} • Jalur: ${if (alert.deliveryChannel == "LAN") "Wi-Fi LAN Langsung" else "Cloud"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Button(
                    onClick = onAcknowledge,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(60.dp)
                        .testTag("acknowledge_alert_button"),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.emerald,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Text(
                        text = if (alert.isOrderInvoice) "SIAP • BUKA NOTA" else "SIAP / MENGERTI",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun RevokedDeviceNotice(
    workspaceName: String,
    onSignOut: () -> Unit
) {
    val palette = LocalIndustrialPalette.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = palette.surfaceLow,
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.5.dp, palette.coral)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Icon(Icons.Default.Block, contentDescription = "Akses Dicabut", tint = palette.coralBright, modifier = Modifier.size(56.dp))
                Text(
                    text = "Akses Perangkat Dicabut",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = palette.coralBright
                )
                Text(
                    text = "Admin ruang kerja $workspaceName telah menonaktifkan akses perangkat ini. Hubungi Admin untuk mendapatkan PIN terbaru.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Button(
                    onClick = onSignOut,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = palette.coral)
                ) {
                    Text("Kembali ke Halaman Login", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
