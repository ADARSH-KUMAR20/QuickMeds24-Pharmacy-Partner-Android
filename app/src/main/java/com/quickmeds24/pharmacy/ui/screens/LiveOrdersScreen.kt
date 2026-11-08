package com.quickmeds24.pharmacy.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeliveryDining
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocalPharmacy
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Divider
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
import com.quickmeds24.pharmacy.data.model.UrgencyLevel
import com.quickmeds24.pharmacy.ui.theme.AmberWarning
import com.quickmeds24.pharmacy.ui.theme.AmberWarningBg
import com.quickmeds24.pharmacy.ui.theme.BlueInfo
import com.quickmeds24.pharmacy.ui.theme.BlueInfoBg
import com.quickmeds24.pharmacy.ui.theme.EmeraldBackground
import com.quickmeds24.pharmacy.ui.theme.EmeraldContainer
import com.quickmeds24.pharmacy.ui.theme.EmeraldDark
import com.quickmeds24.pharmacy.ui.theme.EmeraldPrimary
import com.quickmeds24.pharmacy.ui.theme.PureWhite
import com.quickmeds24.pharmacy.ui.theme.RedUrgent
import com.quickmeds24.pharmacy.ui.theme.RedUrgentBg
import com.quickmeds24.pharmacy.ui.theme.Slate100
import com.quickmeds24.pharmacy.ui.theme.Slate200
import com.quickmeds24.pharmacy.ui.theme.Slate50
import com.quickmeds24.pharmacy.ui.theme.Slate500
import com.quickmeds24.pharmacy.ui.theme.Slate700
import com.quickmeds24.pharmacy.ui.theme.Slate800
import com.quickmeds24.pharmacy.ui.theme.Slate900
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

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Slate50)
    ) {
        // Filter Tabs Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(PureWhite)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OrderFilterTab.values().forEach { tab ->
                val isSelected = (selectedTab == tab)
                FilterChip(
                    selected = isSelected,
                    onClick = { ordersViewModel.selectTab(tab) },
                    label = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(text = tab.label)
                            if (tab == OrderFilterTab.PENDING && pendingCount > 0) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Surface(
                                    shape = CircleShape,
                                    color = if (isSelected) PureWhite else RedUrgent
                                ) {
                                    Text(
                                        text = "$pendingCount",
                                        color = if (isSelected) RedUrgent else PureWhite,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = EmeraldPrimary,
                        selectedLabelColor = PureWhite,
                        containerColor = Slate100,
                        labelColor = Slate700
                    )
                )
            }
        }

        // Orders List
        if (filteredOrders.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Default.Schedule,
                        contentDescription = null,
                        tint = Slate500,
                        modifier = Modifier.size(48.dp)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "No orders found under ${selectedTab.label}",
                        style = MaterialTheme.typography.bodyLarge,
                        color = Slate500
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(
                        onClick = { ordersViewModel.simulateCustomerOrder() },
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
                    ) {
                        Text("Simulate Customer Order")
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                items(filteredOrders, key = { it.id }) { order ->
                    DetailedOrderCard(
                        order = order,
                        clockMs = clockMs,
                        onAccept = { ordersViewModel.promptAcceptOrder(order) },
                        onReject = { ordersViewModel.promptRejectOrder(order) },
                        onAdvanceStatus = { nextStatus ->
                            ordersViewModel.advanceStatus(order.id, nextStatus)
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun DetailedOrderCard(
    order: Order,
    clockMs: Long,
    onAccept: () -> Unit,
    onReject: () -> Unit,
    onAdvanceStatus: (OrderStatus) -> Unit
) {
    val remainingSec = order.getRemainingSeconds(clockMs)
    val urgency = order.getUrgencyLevel(clockMs)

    val mins = remainingSec / 60
    val secs = remainingSec % 60

    val grossTotal = order.items.sumOf { it.quantityConfirmed * it.sellingPrice }
    val commission10 = grossTotal * 0.10
    val netPayout90 = grossTotal * 0.90

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = PureWhite),
        border = androidx.compose.foundation.BorderStroke(
            if (order.status == OrderRequestStatus.PENDING && urgency == UrgencyLevel.URGENT) 2.dp else 1.dp,
            if (order.status == OrderRequestStatus.PENDING && urgency == UrgencyLevel.URGENT) RedUrgent else Slate200
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // Header: ID + Distance + Status / Countdown Badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = order.orderId,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Slate900
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "${order.distanceKm} km away",
                            style = MaterialTheme.typography.bodySmall,
                            color = Slate500
                        )
                    }
                    Text(
                        text = order.customerArea,
                        style = MaterialTheme.typography.bodySmall,
                        color = Slate700,
                        fontWeight = FontWeight.Medium
                    )
                }

                // Badge
                when (order.status) {
                    OrderRequestStatus.PENDING -> {
                        val badgeColor = when (urgency) {
                            UrgencyLevel.URGENT -> RedUrgent
                            UrgencyLevel.WARNING -> AmberWarning
                            UrgencyLevel.NORMAL -> EmeraldPrimary
                        }
                        val badgeBg = when (urgency) {
                            UrgencyLevel.URGENT -> RedUrgentBg
                            UrgencyLevel.WARNING -> AmberWarningBg
                            UrgencyLevel.NORMAL -> EmeraldBackground
                        }

                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = badgeBg,
                            border = androidx.compose.foundation.BorderStroke(1.dp, badgeColor.copy(alpha = 0.5f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Timer,
                                    contentDescription = null,
                                    tint = badgeColor,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (remainingSec > 0) "%02d:%02d".format(mins, secs) else "SLA EXPIRED",
                                    color = badgeColor,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                    OrderRequestStatus.ACCEPTED -> {
                        when (order.orderStatus) {
                            OrderStatus.PREPARING -> {
                                Surface(shape = RoundedCornerShape(8.dp), color = AmberWarningBg) {
                                    Text(
                                        text = "PREPARING",
                                        color = AmberWarning,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            OrderStatus.OUT_FOR_DELIVERY -> {
                                Surface(shape = RoundedCornerShape(8.dp), color = BlueInfoBg) {
                                    Text(
                                        text = "RIDER DISPATCHED",
                                        color = BlueInfo,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            OrderStatus.COMPLETED -> {
                                Surface(shape = RoundedCornerShape(8.dp), color = EmeraldBackground) {
                                    Text(
                                        text = "DELIVERED",
                                        color = EmeraldDark,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            else -> {}
                        }
                    }
                    OrderRequestStatus.REJECTED -> {
                        Surface(shape = RoundedCornerShape(8.dp), color = RedUrgentBg) {
                            Text(
                                text = "DECLINED",
                                color = RedUrgent,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                    OrderRequestStatus.EXPIRED -> {
                        Surface(shape = RoundedCornerShape(8.dp), color = Slate200) {
                            Text(
                                text = "EXPIRED",
                                color = Slate500,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            // Customer Note if any
            if (!order.customerNote.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Slate100,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(imageVector = Icons.Default.Info, contentDescription = null, tint = Slate500, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "\"${order.customerNote}\"",
                            style = MaterialTheme.typography.bodySmall,
                            color = Slate700,
                            fontSize = 12.sp
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Divider(color = Slate200)
            Spacer(modifier = Modifier.height(10.dp))

            // Items breakdown
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                order.items.forEach { item ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${item.quantityConfirmed}x ${item.medicineName}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = Slate900
                            )
                            Text(
                                text = item.composition,
                                style = MaterialTheme.typography.bodySmall,
                                color = Slate500,
                                fontSize = 11.sp
                            )
                        }
                        Text(
                            text = "₹${"%.2f".format(item.subtotal)}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = Slate800
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Financial Breakdown Card (10% commission, 90% direct UPI settlement)
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = EmeraldBackground,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Partner Net Payout (90%)",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = EmeraldDark
                        )
                        Text(
                            text = "Gross ₹${"%.0f".format(grossTotal)} • 10% QM Fee (-₹${"%.0f".format(commission10)})",
                            style = MaterialTheme.typography.labelSmall,
                            color = Slate500
                        )
                    }

                    Text(
                        text = "₹${"%.2f".format(netPayout90)}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = EmeraldDark
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Action Buttons
            when (order.status) {
                OrderRequestStatus.PENDING -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onReject,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(text = "Decline", color = RedUrgent, fontWeight = FontWeight.SemiBold)
                        }
                        Button(
                            onClick = onAccept,
                            modifier = Modifier.weight(1.5f),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
                        ) {
                            Text(text = "Review & Accept", fontWeight = FontWeight.Bold)
                        }
                    }
                }
                OrderRequestStatus.ACCEPTED -> {
                    when (order.orderStatus) {
                        OrderStatus.PREPARING -> {
                            Button(
                                onClick = { onAdvanceStatus(OrderStatus.OUT_FOR_DELIVERY) },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
                            ) {
                                Icon(imageVector = Icons.Default.DeliveryDining, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(text = "Mark Ready for Rider Pickup", fontWeight = FontWeight.Bold)
                            }
                        }
                        OrderStatus.OUT_FOR_DELIVERY -> {
                            Button(
                                onClick = { onAdvanceStatus(OrderStatus.COMPLETED) },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Slate900)
                            ) {
                                Icon(imageVector = Icons.Default.CheckCircle, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(text = "Confirm Delivery Completed", fontWeight = FontWeight.Bold)
                            }
                        }
                        OrderStatus.COMPLETED -> {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Slate100,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(imageVector = Icons.Default.CheckCircle, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Fulfilled & UPI settlement queued",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = EmeraldDark,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                        else -> {}
                    }
                }
                else -> {}
            }
        }
    }
}
