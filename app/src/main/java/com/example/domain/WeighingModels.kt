package com.example.domain

import androidx.compose.runtime.Immutable

enum class UserRole {
    NONE,
    ADMIN,
    EMPLOYEE
}

enum class NotaMode(val maxCells: Int, val label: String, val blockCount: Int) {
    NOTA_30(maxCells = 30, label = "Nota 30", blockCount = 1),
    NOTA_300(maxCells = 300, label = "Nota 300", blockCount = 10);

    companion object {
        fun fromRaw(raw: String?): NotaMode =
            entries.firstOrNull { it.name == raw } ?: NOTA_30
    }
}

@Immutable
data class Commodity(
    val id: String,
    val name: String,
    val sackThresholdKg: Double,
    val autoSackTareKg: Double,
    val sortOrder: Int = 0
)

object DefaultCommodities {
    val list: List<Commodity> = listOf(
        Commodity("cengkeh", "Cengkeh", 80.0, 1.0, 0),
        Commodity("tangkai_cengkeh", "Tangkai Cengkeh", 50.0, 1.0, 1),
        Commodity("kopra", "Kopra", 90.0, 1.0, 2),
        Commodity("coklat", "Coklat", 90.0, 1.0, 3),
        Commodity("pala", "Pala", 80.0, 1.0, 4),
        Commodity("bunga_pala", "Bunga Pala", 30.0, 0.5, 5),
        Commodity("daging_pala", "Daging Pala", 40.0, 0.5, 6),
        Commodity("kupas_botak", "Kupas Botak", 40.0, 0.5, 7),
        Commodity("kupas_babi", "Kupas Babi", 40.0, 0.5, 8),
        Commodity("arang", "Arang", 60.0, 1.0, 9),
        Commodity("merica", "Merica", 90.0, 1.0, 10),
        Commodity("kopi", "Kopi", 80.0, 1.0, 11),
        Commodity("lainnya", "Lainnya", 80.0, 1.0, 12)
    )
}

@Immutable
data class WorkspaceInfo(
    val adminUid: String,
    val adminEmail: String,
    val workspaceName: String,
    val pinHash: String,
    val pinSalt: String,
    val pairingKey: String,
    val lanSecret: String,
    val pinVersion: Int
)

@Immutable
data class PairedDevice(
    val employeeUid: String,
    val employeeEmail: String,
    val deviceLabel: String,
    val status: String, // "active" or "revoked"
    val pinVersion: Int,
    val lastSeenIp: String = "",
    val lastSeenPort: Int = 0,
    val pairedAtMillis: Long = 0L
)

@Immutable
data class PendingTicket(
    val id: String,
    val adminUid: String,
    val employeeUid: String,
    val employeeName: String,
    val depositorName: String,
    val commodityId: String,
    val commodityName: String,
    val sackThresholdKg: Double,
    val autoSackTareKg: Double,
    val mode: NotaMode,
    val weights: List<Double>,
    val totalBrutoKg: Double,
    val totalSacks: Int,
    val createdAtMillis: Long,
    val updatedAtMillis: Long
)

@Immutable
data class ApprovedTicket(
    val id: String,
    val adminUid: String,
    val depositorName: String,
    val commodityId: String,
    val commodityName: String,
    val sackThresholdKg: Double,
    val mode: NotaMode,
    val weights: List<Double>,
    val totalBrutoKg: Double,
    val totalSacks: Int,
    val sackTareKg: Double,
    val moistureDeductionKg: Double,
    val impurityDeductionKg: Double,
    val nettoKg: Double,
    val adminNote: String,
    val weigherName: String,
    val approvedAtMillis: Long,
    val sheetsSynced: Boolean = false
)

@Immutable
data class LanPeer(
    val serviceName: String,
    val employeeUid: String,
    val deviceLabel: String,
    val ipAddress: String,
    val port: Int,
    val isOnline: Boolean = true,
    val lastSeenMillis: Long = System.currentTimeMillis()
)

@Immutable
data class OrderChecklistItem(
    val id: String,
    val name: String,
    val quantity: String,
    val checked: Boolean = false
)

@Immutable
data class LanAlert(
    val id: String,
    val adminUid: String,
    val targetEmployeeUid: String,
    val targetDeviceLabel: String,
    val message: String,
    val senderName: String,
    val deliveryChannel: String, // "LAN" or "FIRESTORE"
    val status: String, // "unread" or "read"
    val sentAtMillis: Long,
    val acknowledgedAtMillis: Long? = null,
    val alertType: String = "TEXT", // "TEXT" or "ORDER_INVOICE"
    val invoiceNumber: String = "",
    val recipientName: String = "",
    val checklistItems: List<OrderChecklistItem> = emptyList(),
    val imageBase64: String = ""
) {
    val isOrderInvoice: Boolean
        get() = alertType == "ORDER_INVOICE" || checklistItems.isNotEmpty() || imageBase64.isNotBlank()
}

@Immutable
data class SessionConfig(
    val role: UserRole = UserRole.NONE,
    val pairedAdminUid: String = "",
    val pairedAdminEmail: String = "",
    val workspaceName: String = "Timbang Gudang",
    val deviceLabel: String = "",
    val lanSecret: String = "",
    val pairingKey: String = "",
    val driveFolderId: String = "",
    val spreadsheetId: String = "",
    val autoSyncSheets: Boolean = true
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
