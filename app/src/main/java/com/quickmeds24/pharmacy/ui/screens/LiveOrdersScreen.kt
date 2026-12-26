package com.quickmeds24.pharmacy.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.quickmeds24.pharmacy.data.model.Order
import com.quickmeds24.pharmacy.data.model.OrderRequestStatus
import com.quickmeds24.pharmacy.data.model.OrderStatus
import com.quickmeds24.pharmacy.ui.components.PartnerPickupMapDialog
import com.quickmeds24.pharmacy.ui.theme.*
import com.quickmeds24.pharmacy.ui.viewmodel.OrderFilterTab
import com.quickmeds24.pharmacy.ui.viewmodel.OrdersViewModel

@Composable
fun LiveOrdersScreen(
    ordersViewModel: OrdersViewModel,
    modifier: Modifier = Modifier
) {
    val selectedTab by ordersViewModel.selectedTab.collectAsState()
    val filteredOrders by ordersViewModel.filteredOrders.collectAsState()
    val pendingCount by ordersViewModel.pendingCount.collectAsState()
    val clockMs by ordersViewModel.currentClockMs.collectAsState()
    var trackedOrderId by remember { mutableStateOf<String?>(null) }

    val activeTrackedOrder = trackedOrderId?.let { id ->
        filteredOrders.firstOrNull { it.id == id }
    }
    if (activeTrackedOrder != null && activeTrackedOrder.riderInfo?.isPrePickup == true) {
        PartnerPickupMapDialog(
            order = activeTrackedOrder,
            onRefreshOrder = { ordersViewModel.refresh() },
            onDismiss = { trackedOrderId = null }
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Slate50)
    ) {
        // Clean 2-tab segmented switcher: Live | Orders
        Surface(color = PureWhite, shadowElevation = 0.dp) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Slate100)
                        .padding(4.dp)
                ) {
                    OrderFilterTab.entries.forEach { tab ->
                        val isSelected = selectedTab == tab
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(9.dp))
                                .background(if (isSelected) PureWhite else Color.Transparent)
                                .clickable { ordersViewModel.selectTab(tab) }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = tab.label,
                                    fontSize = 13.sp,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (isSelected) Slate900 else Slate500
                                )
                                if (tab == OrderFilterTab.LIVE && pendingCount > 0) {
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(EmeraldPrimary)
                                            .padding(horizontal = 6.dp, vertical = 1.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "$pendingCount",
                                            color = PureWhite,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                HorizontalDivider(color = Slate200, thickness = 1.dp)
            }
        }

        if (filteredOrders.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (selectedTab == OrderFilterTab.LIVE) Icons.Default.Schedule else Icons.Default.Inbox,
                        contentDescription = null,
                        tint = Slate300,
                        modifier = Modifier.size(44.dp)
                    )
                    Text(
                        text = if (selectedTab == OrderFilterTab.LIVE) "No live requests right now" else "No orders yet",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Slate700
                    )
                    Text(
                        text = if (selectedTab == OrderFilterTab.LIVE) {
                            "Pending orders appear here until accepted or declined."
                        } else {
                            "Accepted and completed orders move here automatically."
                        },
                        fontSize = 12.sp,
                        color = Slate500
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(filteredOrders, key = { it.id }) { order ->
                    CleanOrderCard(
                        order = order,
                        clockMs = clockMs,
                        onAccept = { ordersViewModel.promptAcceptOrder(order) },
                        onReject = { ordersViewModel.promptRejectOrder(order) },
                        onTrackRider = { trackedOrderId = order.id }
                    )
                }
            }
        }
    }
}

@Composable
private fun CleanOrderCard(
    order: Order,
    clockMs: Long,
    onAccept: () -> Unit,
    onReject: () -> Unit,
    onTrackRider: () -> Unit
) {
    val isPending = order.status == OrderRequestStatus.PENDING
    val remainingSec = order.getRemainingSeconds(clockMs)
    val mins = remainingSec / 60
    val secs = remainingSec % 60

    val grossTotal = order.items.sumOf { it.quantityConfirmed * it.sellingPrice }
    val netPayout90 = grossTotal * 0.90

    val note = order.customerNote ?: ""
    val (statusLabel, statusFg, statusBg) = when {
        isPending -> Triple(String.format("%02d:%02d left", mins, secs), AmberWarning, AmberWarningBg)
        order.status == OrderRequestStatus.REJECTED -> Triple("Declined", RedUrgent, RedUrgentBg)
        order.orderStatus == OrderStatus.COMPLETED || note.contains("DELIVERED", ignoreCase = true) ->
            Triple("Delivered", EmeraldDark, EmeraldBackground)
        order.orderStatus == OrderStatus.OUT_FOR_DELIVERY || note.contains("PICKED UP", ignoreCase = true) || note.contains("OUT FOR DELIVERY", ignoreCase = true) ->
            Triple("Handed to Rider", EmeraldDark, EmeraldBackground)
        note.contains("RIDER ASSIGNED", ignoreCase = true) || note.contains("OUT FOR PICKUP", ignoreCase = true) || note.contains("REACHED PICKUP", ignoreCase = true) ->
            Triple("Rider Coming", EmeraldDark, EmeraldBackground)
        else -> Triple("Accepted • Finding Rider", EmeraldDark, EmeraldBackground)
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = PureWhite),
        border = BorderStroke(
            width = if (isPending) 1.5.dp else 1.dp,
            color = if (isPending) EmeraldPrimary.copy(alpha = 0.45f) else Slate200
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "#${order.orderId}",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Slate900
                    )
                    Text(
                        text = "${order.customerArea} • ${order.distanceKm} km",
                        fontSize = 12.sp,
                        color = Slate500
                    )
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = statusBg
                ) {
                    Text(
                        text = statusLabel,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = statusFg,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
            }

            // Items list
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Slate50)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                order.items.forEach { item ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${item.medicineName} × ${item.quantityRequested}",
                            fontSize = 13.sp,
                            color = Slate800,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "₹${"%.2f".format(item.quantityRequested * item.sellingPrice)}",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = Slate700
                        )
                    }
                }
                HorizontalDivider(color = Slate200, modifier = Modifier.padding(vertical = 2.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Your payout (90%)", fontSize = 12.sp, color = Slate500)
                    Text(
                        "₹${"%.2f".format(netPayout90)}",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = EmeraldPrimary
                    )
                }
            }

            // Rider info (shown on accepted / handed-over orders)
            val note = order.customerNote
            if (!note.isNullOrBlank() && note.startsWith("Shiprocket")) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(BlueInfoBg)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.LocalShipping,
                        contentDescription = null,
                        tint = Slate600,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = note,
                        fontSize = 11.sp,
                        color = Slate700,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            // Track Rider to Shop button — ONLY shown for accepted orders BEFORE pickup!
            if (order.riderInfo?.isPrePickup == true) {
                OutlinedButton(
                    onClick = onTrackRider,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(42.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.MyLocation,
                        contentDescription = null,
                        tint = EmeraldPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Track Rider Coming to Shop",
                        color = EmeraldPrimary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp
                    )
                }
            }

            // Actions for pending live orders only
            if (isPending) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onReject,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, Slate200),
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                    ) {
                        Text("Decline", color = RedUrgent, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    }
                    Button(
                        onClick = onAccept,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                        modifier = Modifier
                            .weight(1.4f)
                            .height(44.dp)
                    ) {
                        Text("Accept Order", color = PureWhite, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}
