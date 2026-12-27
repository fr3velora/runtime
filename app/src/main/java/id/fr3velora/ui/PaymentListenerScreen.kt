package id.fr3velora

import android.content.Intent
import android.os.Build
import android.provider.Settings as AndroidSettings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.fr3velora.service.PaymentListenerPrefs
import id.fr3velora.service.PaymentNotificationListener
import id.fr3velora.service.PaymentRequestItem
import id.fr3velora.service.PaymentRequestStatus
import id.fr3velora.service.PaymentRequestStore

private enum class RequestFilter(val label: String) {
    ALL("Semua"),
    PENDING("Tertunda"),
    SUCCESS("Sukses"),
    CANCELLED("Batal"),
}

@Composable
internal fun ListenerHomeScreen(
    vm: MainViewModel,
    onOpenSettings: () -> Unit,
    onOpenProfile: () -> Unit,
) {
    val ctx = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val account by CloudSync.state.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val requests by PaymentRequestStore.items.collectAsStateWithLifecycle()

    var listenerOn by remember { mutableStateOf(PaymentNotificationListener.enabled(ctx)) }
    var skipped by remember { mutableStateOf(PaymentListenerPrefs.skippedNoLoginCount(ctx)) }
    var filter by remember { mutableStateOf(RequestFilter.ALL) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var receiptItem by remember { mutableStateOf<PaymentRequestItem?>(null) }

    LaunchedEffect(Unit) {
        PaymentRequestStore.ensureLoaded(ctx)
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        listenerOn = PaymentNotificationListener.enabled(ctx)
        skipped = PaymentListenerPrefs.skippedNoLoginCount(ctx)
        PaymentRequestStore.refresh(ctx)
    }

    val summary = remember(requests) { PaymentRequestStore.summarize(requests) }
    val filtered = remember(requests, filter) {
        when (filter) {
            RequestFilter.ALL -> requests
            RequestFilter.PENDING -> requests.filter { it.status == PaymentRequestStatus.PENDING }
            RequestFilter.SUCCESS -> requests.filter { it.status == PaymentRequestStatus.SUCCESS }
            RequestFilter.CANCELLED -> requests.filter { it.status == PaymentRequestStatus.CANCELLED }
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Reveal(0) {
            ScreenHeader(
                kicker = "LISTENER PEMBAYARAN",
                title = "Beranda Listener",
                subtitle = "Pendapatan, request pembayaran, konfirmasi manual & struk",
                trailing = {
                    Pill(
                        text = if (listenerOn) "AKTIF" else "BELUM",
                        color = if (listenerOn) Success else Warning,
                        pulse = listenerOn,
                    )
                },
            )
        }

        // ===== 1. RINGKASAN PENDAPATAN & STATISTIK =====
        Reveal(1) {
            Panel(glow = if (summary.totalRevenue > 0L) Success else Accent) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Kicker("PENDAPATAN TOTAL", Success)
                        Text(
                            PaymentRequestStore.formatRupiah(summary.totalRevenue),
                            color = Text1,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = Mono,
                        )
                        Text(
                            "Dari ${summary.successCount} transaksi sukses",
                            color = Text2,
                            fontSize = 11.sp,
                        )
                    }
                    IconBadge(icon = Ic.Zap, tint = Success, size = 42.dp)
                }

                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    StatMiniCard(
                        label = "TOTAL REQ",
                        value = summary.totalRequests.toString(),
                        sub = "Semua",
                        color = Accent,
                        modifier = Modifier.weight(1f),
                    )
                    StatMiniCard(
                        label = "TERTUNDA",
                        value = summary.pendingCount.toString(),
                        sub = if (summary.pendingAmount > 0L) PaymentRequestStore.formatRupiah(summary.pendingAmount) else "Rp 0",
                        color = Warning,
                        modifier = Modifier.weight(1f),
                    )
                    StatMiniCard(
                        label = "BATAL",
                        value = summary.cancelledCount.toString(),
                        sub = "Dibatalkan",
                        color = Danger,
                        modifier = Modifier.weight(1f),
                    )
                }

                Divider()

                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        if (listenerOn) "Listener notifikasi aktif" else "Listener notifikasi belum aktif",
                        color = if (listenerOn) Success else Warning,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        if (account.loggedIn) "Akun terhubung" else "Belum login",
                        color = if (account.loggedIn) Text2 else Warning,
                        fontSize = 11.sp,
                    )
                }

                if (!account.loggedIn) {
                    GhostButton(
                        text = "Masuk di Profil untuk sinkronisasi server",
                        icon = Ic.User,
                        onClick = onOpenProfile,
                        modifier = Modifier.fillMaxWidth(),
                        tint = Warning,
                        compact = true,
                    )
                }

                if (skipped > 0) {
                    Text(
                        "$skipped pembayaran dilewati karena belum login (terakhir ${PaymentRequestStore.formatRupiah(PaymentListenerPrefs.skippedLastAmount(ctx))}).",
                        fontSize = 11.sp,
                        color = Warning,
                    )
                }

                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    PrimaryActionButton(
                        text = "Buat Request",
                        icon = Ic.Plus,
                        container = Accent,
                        content = Ink,
                        onClick = { showCreateDialog = true },
                        modifier = Modifier.weight(1f),
                    )
                    GhostButton(
                        text = "Setelan",
                        icon = Ic.Settings,
                        onClick = onOpenSettings,
                        modifier = Modifier.weight(0.75f),
                        tint = Accent,
                    )
                }
            }
        }

        // ===== 2. DAFTAR REQUEST PEMBAYARAN =====
        Reveal(2) {
            Panel {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Box(Modifier.weight(1f)) {
                        SectionHead(
                            icon = Ic.Activity,
                            title = "Daftar request pembayaran",
                            subtitle = "Konfirmasi sukses/batal manual atau cetak struk",
                        )
                    }
                    if (requests.any { it.status != PaymentRequestStatus.PENDING }) {
                        Text(
                            "Bersihkan",
                            color = Danger,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clickable {
                                    PaymentRequestStore.clearHistory(ctx)
                                    PopupFeedbackBus.show("Riwayat selesai dibersihkan")
                                }
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                        )
                    }
                }

                Row(
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    RequestFilter.entries.forEach { f ->
                        val count = when (f) {
                            RequestFilter.ALL -> summary.totalRequests
                            RequestFilter.PENDING -> summary.pendingCount
                            RequestFilter.SUCCESS -> summary.successCount
                            RequestFilter.CANCELLED -> summary.cancelledCount
                        }
                        val selected = filter == f
                        Row(
                            Modifier
                                .clip(RectangleShape)
                                .background(if (selected) Accent.copy(alpha = 0.16f) else Bg0.copy(alpha = 0.65f))
                                .pixelBorder(if (selected) Accent else Line)
                                .clickable { filter = f }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Text(
                                "${f.label} ($count)",
                                fontSize = 11.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) Accent else Text2,
                            )
                        }
                    }
                }

                if (filtered.isEmpty()) {
                    Banner(
                        icon = Ic.File,
                        text = if (requests.isEmpty()) {
                            "Belum ada request pembayaran. Ketuk 'Buat Request' untuk membuat tagihan atau tunggu notifikasi dompet masuk."
                        } else {
                            "Tidak ada request dengan filter '${filter.label}'."
                        },
                        color = Frame,
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        filtered.forEach { item ->
                            RequestLedgerCard(
                                item = item,
                                onCopyId = {
                                    clipboard.setText(AnnotatedString(item.id))
                                    PopupFeedbackBus.show("ID ${item.id} disalin")
                                },
                                onManualSuccess = {
                                    PaymentRequestStore.markManualSuccess(ctx, item.id)
                                    PopupFeedbackBus.show("${item.id} ditandai SUKSES (Manual)")
                                },
                                onManualCancel = {
                                    PaymentRequestStore.markManualCancelled(ctx, item.id)
                                    PopupFeedbackBus.show("${item.id} dibatalkan (Manual)")
                                },
                                onOpenReceipt = { receiptItem = item },
                                onDelete = {
                                    PaymentRequestStore.deleteRequest(ctx, item.id)
                                    PopupFeedbackBus.show("${item.id} dihapus")
                                },
                            )
                        }
                    }
                }
            }
        }

        CreditBar("Fr3velora • Listener Pembayaran")
    }

    if (showCreateDialog) {
        CreatePaymentRequestDialog(
            onDismiss = { showCreateDialog = false },
            onCreate = { amount, wallet, note, customId ->
                val created = PaymentRequestStore.createRequest(
                    context = ctx,
                    amount = amount,
                    walletLabel = wallet,
                    note = note,
                    customId = customId,
                )
                showCreateDialog = false
                PopupFeedbackBus.show("Request ${created.id} dibuat")
            },
        )
    }

    receiptItem?.let { item ->
        PaymentReceiptDialog(
            item = item,
            brandTitle = settings.brandTitle,
            brandTagline = settings.brandTagline,
            onDismiss = { receiptItem = null },
            onPrint = {
                PaymentReceiptHelper.printReceipt(ctx, item, settings.brandTitle, settings.brandTagline)
            },
            onSave = {
                PaymentReceiptHelper.saveReceiptToDownloads(ctx, item, settings.brandTitle, settings.brandTagline)
                    .onSuccess { path -> PopupFeedbackBus.show("Struk disimpan: $path") }
                    .onFailure { err -> PopupFeedbackBus.show("Gagal simpan struk: ${err.message.orEmpty()}", isError = true) }
            },
            onShare = {
                PaymentReceiptHelper.shareReceiptText(ctx, item, settings.brandTitle, settings.brandTagline)
            },
        )
    }
}

@Composable
private fun StatMiniCard(
    label: String,
    value: String,
    sub: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .clip(RectangleShape)
            .background(Bg0.copy(alpha = 0.72f))
            .pixelBorder(color.copy(alpha = 0.45f))
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(label, style = Type.micro, color = Text3, maxLines = 1)
        Text(
            value,
            color = color,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = Mono,
            maxLines = 1,
        )
        Text(
            sub,
            color = Text2,
            fontSize = 10.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun RequestLedgerCard(
    item: PaymentRequestItem,
    onCopyId: () -> Unit,
    onManualSuccess: () -> Unit,
    onManualCancel: () -> Unit,
    onOpenReceipt: () -> Unit,
    onDelete: () -> Unit,
) {
    val statusColor = when (item.status) {
        PaymentRequestStatus.PENDING -> Warning
        PaymentRequestStatus.SUCCESS -> Success
        PaymentRequestStatus.CANCELLED -> Danger
    }

    Column(
        Modifier
            .fillMaxWidth()
            .clip(RectangleShape)
            .background(Bg0.copy(alpha = 0.72f))
            .pixelBorder(statusColor.copy(alpha = 0.55f))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                Modifier
                    .weight(1f)
                    .clickable(onClick = onCopyId),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Text(
                    item.id,
                    color = Accent,
                    fontSize = 12.sp,
                    fontFamily = Mono,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                AppIcon(Ic.Copy, contentDescription = "Salin ID", tint = Text3, modifier = Modifier.size(13.dp))
            }
            Pill(
                text = item.status.label,
                color = statusColor,
                pulse = item.status == PaymentRequestStatus.PENDING,
            )
        }

        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    PaymentRequestStore.formatRupiah(item.amount),
                    color = Text1,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = Mono,
                )
                Text(
                    "${item.walletLabel} • ${PaymentRequestStore.formatTimestamp(item.updatedAt)}",
                    color = Text2,
                    fontSize = 10.sp,
                )
                if (item.confirmMode.label != "-") {
                    Text(
                        "Konfirmasi: ${item.confirmMode.label}",
                        color = Text3,
                        fontSize = 10.sp,
                    )
                }
                if (item.note.isNotBlank()) {
                    Text(
                        "Catatan: ${item.note}",
                        color = Text2,
                        fontSize = 11.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (item.status == PaymentRequestStatus.PENDING) {
                GhostButton(
                    text = "Sukses",
                    icon = Ic.Check,
                    onClick = onManualSuccess,
                    modifier = Modifier.weight(1f),
                    tint = Success,
                    compact = true,
                )
                GhostButton(
                    text = "Batal",
                    icon = Ic.Close,
                    onClick = onManualCancel,
                    modifier = Modifier.weight(1f),
                    tint = Danger,
                    compact = true,
                )
                GhostButton(
                    text = "Struk",
                    icon = Ic.File,
                    onClick = onOpenReceipt,
                    modifier = Modifier.weight(0.9f),
                    tint = Accent,
                    compact = true,
                )
            } else {
                GhostButton(
                    text = "Struk & Cetak",
                    icon = Ic.File,
                    onClick = onOpenReceipt,
                    modifier = Modifier.weight(1f),
                    tint = Accent,
                    compact = true,
                )
                GhostButton(
                    text = "Hapus",
                    icon = Ic.Trash,
                    onClick = onDelete,
                    modifier = Modifier.weight(0.65f),
                    tint = Danger,
                    compact = true,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CreatePaymentRequestDialog(
    onDismiss: () -> Unit,
    onCreate: (amount: Long, wallet: String, note: String, customId: String) -> Unit,
) {
    var amountInput by remember { mutableStateOf("") }
    var customIdInput by remember { mutableStateOf("") }
    var noteInput by remember { mutableStateOf("") }
    val walletOptions = remember {
        (PaymentListenerPrefs.knownWallets.values.toList() + "QRIS").distinct()
    }
    var selectedWallet by remember { mutableStateOf(walletOptions.firstOrNull() ?: "DANA") }

    val parsedAmount = amountInput.filter(Char::isDigit).toLongOrNull() ?: 0L

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 400.dp),
            shape = RectangleShape,
            color = Bg1,
            border = androidx.compose.foundation.BorderStroke(2.dp, LineStrong),
        ) {
            Column(
                Modifier
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SectionHead(
                    icon = Ic.Plus,
                    title = "Buat request pembayaran",
                    subtitle = "Tagihan baru dengan status tertunda",
                )

                Field(
                    value = amountInput,
                    onChange = { amountInput = it.filter(Char::isDigit).take(12) },
                    label = "Nominal (Rp)",
                    icon = Ic.Zap,
                    placeholder = "Contoh: 50000",
                    compact = true,
                )

                Field(
                    value = customIdInput,
                    onChange = { customIdInput = it.take(32) },
                    label = "ID Request (opsional)",
                    icon = Ic.Hash,
                    placeholder = "Otomatis jika dikosongkan",
                    compact = true,
                )

                Kicker("DOMPET / METODE", Accent)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    walletOptions.forEach { w ->
                        val active = selectedWallet == w
                        Box(
                            Modifier
                                .clip(RectangleShape)
                                .background(if (active) Accent.copy(alpha = 0.16f) else Bg0)
                                .pixelBorder(if (active) Accent else Line)
                                .clickable { selectedWallet = w }
                                .padding(horizontal = 8.dp, vertical = 5.dp),
                        ) {
                            Text(
                                w,
                                fontSize = 11.sp,
                                color = if (active) Accent else Text2,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                            )
                        }
                    }
                }

                Field(
                    value = noteInput,
                    onChange = { noteInput = it.take(120) },
                    label = "Catatan (opsional)",
                    icon = Ic.File,
                    placeholder = "Mis. Order #101 / Paket VIP",
                    compact = true,
                )

                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    GhostButton(
                        text = "Batal",
                        icon = Ic.Close,
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                        compact = true,
                    )
                    PrimaryActionButton(
                        text = "Buat",
                        icon = Ic.Check,
                        container = Accent,
                        content = Ink,
                        enabled = parsedAmount > 0L,
                        onClick = { onCreate(parsedAmount, selectedWallet, noteInput, customIdInput) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun PaymentReceiptDialog(
    item: PaymentRequestItem,
    brandTitle: String,
    brandTagline: String,
    onDismiss: () -> Unit,
    onPrint: () -> Unit,
    onSave: () -> Unit,
    onShare: () -> Unit,
) {
    val statusColor = when (item.status) {
        PaymentRequestStatus.PENDING -> Warning
        PaymentRequestStatus.SUCCESS -> Success
        PaymentRequestStatus.CANCELLED -> Danger
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 400.dp),
            shape = RectangleShape,
            color = Bg1,
            border = androidx.compose.foundation.BorderStroke(2.dp, LineStrong),
        ) {
            Column(
                Modifier
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Column(
                    Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        brandTitle.ifBlank { "FR3VELORA" }.uppercase(),
                        color = Accent,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = Mono,
                    )
                    if (brandTagline.isNotBlank()) {
                        Text(brandTagline, color = Text3, fontSize = 10.sp)
                    }
                    Spacer(Modifier.height(4.dp))
                    Pill(text = "STRUK PEMBAYARAN", color = statusColor)
                }

                Divider()

                ReceiptRow("ID Request", item.id, mono = true)
                ReceiptRow("Status", item.status.label, valueColor = statusColor)
                ReceiptRow("Dompet", item.walletLabel)
                ReceiptRow("Konfirmasi", item.confirmMode.label)
                ReceiptRow("Dibuat", PaymentRequestStore.formatTimestamp(item.createdAt))
                ReceiptRow("Diperbarui", PaymentRequestStore.formatTimestamp(item.updatedAt))
                if (item.note.isNotBlank()) {
                    ReceiptRow("Catatan", item.note)
                }

                Divider()

                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("TOTAL", color = Text2, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Text(
                        PaymentRequestStore.formatRupiah(item.amount),
                        color = Text1,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = Mono,
                    )
                }

                Divider()

                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    PrimaryActionButton(
                        text = "Cetak",
                        icon = Ic.File,
                        container = Accent,
                        content = Ink,
                        onClick = onPrint,
                        modifier = Modifier.weight(1f),
                    )
                    GhostButton(
                        text = "Simpan",
                        icon = Ic.Download,
                        onClick = onSave,
                        modifier = Modifier.weight(1f),
                        tint = Success,
                        compact = true,
                    )
                }

                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    GhostButton(
                        text = "Bagikan Teks",
                        icon = Ic.Send,
                        onClick = onShare,
                        modifier = Modifier.weight(1f),
                        compact = true,
                    )
                    GhostButton(
                        text = "Tutup",
                        icon = Ic.Close,
                        onClick = onDismiss,
                        modifier = Modifier.weight(0.75f),
                        compact = true,
                    )
                }
            }
        }
    }
}

@Composable
private fun ReceiptRow(
    label: String,
    value: String,
    mono: Boolean = false,
    valueColor: Color = Text1,
) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
    ) {
        Text(label, color = Text3, fontSize = 11.sp, modifier = Modifier.weight(0.42f))
        Text(
            value,
            color = valueColor,
            fontSize = 11.sp,
            fontFamily = if (mono) Mono else TechFont,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(0.58f),
        )
    }
}

@Composable
internal fun ListenerSettingsScreen() {
    val ctx = LocalContext.current

    var showListenerDisclosure by remember { mutableStateOf(false) }
    var listenerOn by remember { mutableStateOf(PaymentNotificationListener.enabled(ctx)) }
    var popupOn by remember { mutableStateOf(PaymentListenerPrefs.popupEnabled(ctx)) }
    var speechOn by remember { mutableStateOf(PaymentListenerPrefs.speechEnabled(ctx)) }
    var wallets by remember { mutableStateOf(PaymentListenerPrefs.selectedWallets(ctx)) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        listenerOn = PaymentNotificationListener.enabled(ctx)
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Reveal(0) {
            ScreenHeader(
                kicker = "SETELAN LISTENER",
                title = "Pengaturan Listener",
                subtitle = "Akses notifikasi sistem, popup, suara, dan sumber dompet",
                trailing = {
                    Pill(
                        text = if (listenerOn) "AKTIF" else "BELUM",
                        color = if (listenerOn) Success else Warning,
                        pulse = listenerOn,
                    )
                },
            )
        }

        // ===== 1. AKSES NOTIFIKASI =====
        Panel(glow = if (!listenerOn) Warning else null) {
            SectionHead(
                icon = Ic.Zap,
                title = "Akses notifikasi dompet",
                subtitle = "Izin Android untuk membaca notifikasi pembayaran",
                tint = if (listenerOn) Accent else Warning,
            )

            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Akses notifikasi", color = Text2, fontSize = 12.sp)
                Pill(
                    text = if (listenerOn) "AKTIF" else "BELUM",
                    color = if (listenerOn) Success else Warning,
                )
            }

            Text(
                "Fitur ini membaca isi notifikasi dari aplikasi dompet yang kamu pilih di bawah untuk mendeteksi nominal pembayaran masuk. Nominal dikirim ke akunmu sendiri agar bisa muncul sebagai popup/suara.",
                style = Type.caption,
                color = Text2,
            )

            PrimaryActionButton(
                text = if (listenerOn) "Kelola akses notifikasi" else "Aktifkan akses notifikasi",
                icon = Ic.Settings,
                container = if (listenerOn) Bg3 else Accent,
                content = if (listenerOn) Text1 else Ink,
                onClick = {
                    if (listenerOn) {
                        val intent = Intent(AndroidSettings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        runCatching { ctx.startActivity(intent) }
                    } else {
                        showListenerDisclosure = true
                    }
                },
            )

            if (Build.VERSION.SDK_INT >= 33 && !listenerOn) {
                Banner(
                    icon = Ic.Alert,
                    text = "Android 13+: jika tombol akses notifikasi tidak bisa diketuk, buka Info Aplikasi → titik tiga → Izinkan setelan yang dibatasi.",
                    color = Frame,
                )
            }
        }

        // ===== 2. POPUP & SUARA =====
        Panel {
            SectionHead(
                icon = Ic.Volume,
                title = "Notifikasi & suara",
                subtitle = "Atur respons saat pembayaran masuk terdeteksi",
            )

            ListenerToggleRow(
                title = "Popup pembayaran",
                subtitle = "Tampilkan notifikasi saat pembayaran cocok",
                checked = popupOn,
                onCheckedChange = {
                    popupOn = it
                    PaymentListenerPrefs.setPopupEnabled(ctx, it)
                },
            )

            ListenerToggleRow(
                title = "Suara pembayaran",
                subtitle = "Bacakan nominal pembayaran masuk",
                checked = speechOn,
                onCheckedChange = {
                    speechOn = it
                    PaymentListenerPrefs.setSpeechEnabled(ctx, it)
                },
            )
        }

        // ===== 3. SUMBER DOMPET DIGITAL =====
        Panel {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Box(Modifier.weight(1f)) {
                    SectionHead(
                        icon = Ic.Activity,
                        title = "Sumber dompet digital",
                        subtitle = "Pilih aplikasi dompet yang dipantau",
                    )
                }
                Pill(
                    text = "${wallets.size}/${PaymentListenerPrefs.knownWallets.size} AKTIF",
                    color = if (wallets.isNotEmpty()) Accent else Text3,
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                PaymentListenerPrefs.knownWallets.forEach { (pkg, label) ->
                    ListenerToggleRow(
                        title = label,
                        subtitle = pkg,
                        checked = pkg in wallets,
                        onCheckedChange = {
                            wallets = PaymentListenerPrefs.updateWalletSelection(ctx, pkg, it)
                        },
                        compact = true,
                    )
                }
            }
        }

        CreditBar("Fr3velora • Setelan Listener")
    }

    if (showListenerDisclosure) {
        ConfirmDialog(
            title = "Akses notifikasi dompet digital",
            text = "Fr3velora akan membaca notifikasi dari aplikasi dompet yang kamu aktifkan di bawah (mis. DANA, GoPay), untuk mengenali nominal pembayaran masuk saja — bukan isi notifikasi lain. Nominal itu dikirim ke akunmu sendiri lewat server Fr3velora agar bisa memicu popup/suara di HP ini. Langkah berikutnya membuka setelan sistem Android; kamu yang memilih dan bisa mencabut akses ini kapan saja.",
            confirm = "Lanjut ke setelan sistem",
            onDismiss = { showListenerDisclosure = false },
            onConfirm = {
                showListenerDisclosure = false
                val intent = Intent(AndroidSettings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                runCatching { ctx.startActivity(intent) }
            },
        )
    }
}

@Composable
private fun ListenerToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    compact: Boolean = false,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RectangleShape)
            .background(Bg0.copy(alpha = 0.65f), RectangleShape)
            .pixelBorder(if (checked) Frame.copy(alpha = 0.55f) else Line)
            .clickable(role = Role.Switch) { onCheckedChange(!checked) }
            .padding(horizontal = 10.dp, vertical = if (compact) 6.dp else 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                title,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (checked) Text1 else Text2,
            )
            Text(
                subtitle,
                fontSize = 10.sp,
                fontFamily = if (compact) Mono else TechFont,
                color = Text3,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = lockSwitchColors(),
        )
    }
}
