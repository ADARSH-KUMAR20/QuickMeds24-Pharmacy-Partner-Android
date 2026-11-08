package com.quickmeds24.pharmacy.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.AddAlert
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeliveryDining
import androidx.compose.material.icons.filled.LocalPharmacy
import androidx.compose.material.icons.filled.LockClock
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Divider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.quickmeds24.pharmacy.data.model.Order
import com.quickmeds24.pharmacy.data.model.OrderRequestStatus
import com.quickmeds24.pharmacy.data.model.OrderStatus
import com.quickmeds24.pharmacy.data.model.UrgencyLevel
import com.quickmeds24.pharmacy.ui.theme.AmberWarning
import com.quickmeds24.pharmacy.ui.theme.AmberWarningBg
import com.quickmeds24.pharmacy.ui.theme.EmeraldBackground
import com.quickmeds24.pharmacy.ui.theme.EmeraldContainer
import com.quickmeds24.pharmacy.ui.theme.EmeraldDark
import com.quickmeds24.pharmacy.ui.theme.EmeraldPrimary
import com.quickmeds24.pharmacy.ui.theme.PureWhite
import com.quickmeds24.pharmacy.ui.theme.RedUrgent
import com.quickmeds24.pharmacy.ui.theme.RedUrgentBg
import com.quickmeds24.pharmacy.ui.theme.Slate100
import com.quickmeds24.pharmacy.ui.theme.Slate200
import com.quickmeds24.pharmacy.ui.theme.Slate500
import com.quickmeds24.pharmacy.ui.theme.Slate700
import com.quickmeds24.pharmacy.ui.theme.Slate800
import com.quickmeds24.pharmacy.ui.theme.Slate900
import com.quickmeds24.pharmacy.ui.viewmodel.OrdersViewModel
import com.quickmeds24.pharmacy.util.PermissionHelper

@Composable
fun DashboardScreen(
    ordersViewModel: OrdersViewModel,
    onNavigateToOrders: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val kpi by ordersViewModel.kpiSummary.collectAsState()
    val orders by ordersViewModel.orders.collectAsState()
    val clockMs by ordersViewModel.currentClockMs.collectAsState()
    val isAutoTimerRunning by ordersViewModel.isAutoTimerRunning.collectAsState()
    val isForegroundServiceActive by ordersViewModel.isForegroundServiceActive.collectAsState()
    val killedAppTestStatus by ordersViewModel.killedAppTestStatus.collectAsState()

    val hasOverlayPermission = remember(clockMs) { PermissionHelper.canDrawOverlays(context) }
    val isBatteryIgnored = remember(clockMs) { PermissionHelper.isBatteryOptimizationIgnored(context) }

    val pendingOrders = orders.filter { it.status == OrderRequestStatus.PENDING }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(PureWhite),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Partner Store Header Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Slate900)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(EmeraldPrimary),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.LocalPharmacy,
                                    contentDescription = null,
                                    tint = PureWhite,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "QuickMeds Care Chemist",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = PureWhite
                                )
                                Text(
                                    text = "ID: QM-KA-BLR-104 • Koramangala 4th Block",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Slate500
                                )
                            }
                        }

                        // Online indicator
                        Surface(
                            shape = CircleShape,
                            color = EmeraldDark.copy(alpha = 0.3f),
                            border = androidx.compose.foundation.BorderStroke(1.dp, EmeraldPrimary)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(EmeraldPrimary)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = "LIVE",
                                    color = EmeraldPrimary,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Transparent Partner Commission Pill
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = PureWhite.copy(alpha = 0.08f)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.VerifiedUser,
                                contentDescription = null,
                                tint = EmeraldPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Fair Partner Terms: 10% Platform Fee • 90% Direct UPI Payout",
                                color = PureWhite,
                                style = MaterialTheme.typography.bodySmall,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }
        }

        // 2. Astrotalk / Uber Style Permission Warning Banner (If not yet enabled)
        if (!hasOverlayPermission || !isBatteryIgnored) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = AmberWarningBg),
                    border = androidx.compose.foundation.BorderStroke(1.5.dp, AmberWarning)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(imageVector = Icons.Default.Warning, contentDescription = null, tint = AmberWarning)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Emergency Popup Access Required",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = Slate900
                            )
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        Text(
                            text = "Just like Astrotalk, Uber, and Swiggy Partner apps, Android requires these two permissions to pop up over other apps (WhatsApp, YouTube) and awaken the phone when killed:",
                            style = MaterialTheme.typography.bodySmall,
                            color = Slate700,
                            fontSize = 12.sp
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        if (!hasOverlayPermission) {
                            Button(
                                onClick = { PermissionHelper.openOverlaySettings(context) },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = AmberWarning)
                            ) {
                                Icon(imageVector = Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("1. Enable 'Display Over Other Apps'", fontWeight = FontWeight.Bold)
                            }
                        }

                        if (!isBatteryIgnored) {
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = { PermissionHelper.requestIgnoreBatteryOptimization(context) },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(imageVector = Icons.Default.BatteryChargingFull, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("2. Allow Unrestricted Battery Mode", fontWeight = FontWeight.Bold, color = Slate900)
                            }
                        }
                    }
                }
            }
        }

        // 3. Uber-Style Incoming Order Simulation Trigger, Background Service & Killed App Test
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = EmeraldBackground),
                border = androidx.compose.foundation.BorderStroke(1.5.dp, EmeraldPrimary.copy(alpha = 0.4f))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    // Header + Alert Now Button
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(EmeraldPrimary),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.NotificationsActive,
                                    contentDescription = null,
                                    tint = PureWhite,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "Emergency Order Intake Controller",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = EmeraldDark
                                )
                                Text(
                                    text = "Rings loudly over other apps & lockscreen like Astrotalk",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Slate700,
                                    fontSize = 11.sp
                                )
                            }
                        }

                        Button(
                            onClick = { ordersViewModel.simulateCustomerOrder(context) },
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Icon(imageVector = Icons.Default.AddAlert, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(text = "Alert Now", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Divider(color = EmeraldContainer)
                    Spacer(modifier = Modifier.height(10.dp))

                    // Foreground Service Switch (Uber Partner mode)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.PowerSettingsNew,
                                contentDescription = null,
                                tint = if (isForegroundServiceActive) EmeraldPrimary else Slate500,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = if (isForegroundServiceActive) "Background Service RUNNING" else "Background Service Offline",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isForegroundServiceActive) EmeraldDark else Slate700
                                )
                                Text(
                                    text = "Listens in background when app is minimized or screen is OFF",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Slate500,
                                    fontSize = 11.sp
                                )
                            }
                        }

                        Switch(
                            checked = isForegroundServiceActive,
                            onCheckedChange = { ordersViewModel.toggleForegroundService(context) },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = PureWhite,
                                checkedTrackColor = EmeraldPrimary
                            )
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Divider(color = EmeraldContainer)
                    Spacer(modifier = Modifier.height(10.dp))

                    // Auto-Timer Toggle Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Timer,
                                contentDescription = null,
                                tint = if (isAutoTimerRunning) EmeraldPrimary else Slate500,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = if (isAutoTimerRunning) "Auto-Timer ACTIVE (Every 35s)" else "Auto-Timer Paused",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isAutoTimerRunning) EmeraldDark else Slate700
                                )
                                Text(
                                    text = "Fires incoming orders on a timer continuously",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Slate500,
                                    fontSize = 11.sp
                                )
                            }
                        }

                        Switch(
                            checked = isAutoTimerRunning,
                            onCheckedChange = { ordersViewModel.toggleAutoTimer(context) },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = PureWhite,
                                checkedTrackColor = EmeraldPrimary
                            )
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Divider(color = EmeraldContainer)
                    Spacer(modifier = Modifier.height(10.dp))

                    // Test App Killed Scenario (AlarmManager trigger)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.LockClock,
                                contentDescription = null,
                                tint = AmberWarning,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = "Test App Killed Scenario (Alarm Clock API)",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Slate900
                                )
                                Text(
                                    text = "Schedules 15s alarm. Kill/swipe app & lock phone to test!",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Slate500,
                                    fontSize = 11.sp
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = { ordersViewModel.scheduleKilledAppTest(context, 15) },
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(text = "Test in 15s", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = AmberWarning)
                        }
                    }

                    // Scheduled alert pill if active
                    if (killedAppTestStatus != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = AmberWarningBg,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "⏳ ${killedAppTestStatus}",
                                color = AmberWarning,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }
        }

        // 4. Four KPI Metric Cards (including Partner Net Payout)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    KpiStatCard(
                        modifier = Modifier.weight(1f),
                        title = "Today Orders",
                        value = "${kpi?.todayOrdersCount ?: 24}",
                        subtitle = "100% on-time",
                        icon = Icons.Default.ShoppingBag,
                        iconTint = EmeraldPrimary,
                        iconBg = EmeraldContainer
                    )
                    KpiStatCard(
                        modifier = Modifier.weight(1f),
                        title = "Gross Revenue",
                        value = "₹${"%.0f".format(kpi?.todayGrossRevenue ?: 18460.0)}",
                        subtitle = "Gross customer bill",
                        icon = Icons.Default.Payments,
                        iconTint = Slate800,
                        iconBg = Slate100
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Partner Net Payout Card (Emphasized)
                    KpiStatCard(
                        modifier = Modifier.weight(1f),
                        title = "Partner Net Payout (90%)",
                        value = "₹${"%.0f".format(kpi?.partnerNetPayout ?: 16614.0)}",
                        subtitle = "Direct UPI daily",
                        icon = Icons.Default.CheckCircle,
                        iconTint = PureWhite,
                        iconBg = EmeraldPrimary,
                        cardContainerColor = EmeraldBackground,
                        highlightBorder = true
                    )
                    KpiStatCard(
                        modifier = Modifier.weight(1f),
                        title = "Avg Fulfillment",
                        value = "${kpi?.avgFulfillmentMins ?: 7.2}m",
                        subtitle = "SLA adherence 98.4%",
                        icon = Icons.Default.AccessTime,
                        iconTint = AmberWarning,
                        iconBg = AmberWarningBg
                    )
                }
            }
        }

        // 5. Pending SLA Orders Section
        if (pendingOrders.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "Action Needed Now",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Slate900
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            shape = CircleShape,
                            color = RedUrgent
                        ) {
                            Text(
                                text = "${pendingOrders.size}",
                                color = PureWhite,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = onNavigateToOrders,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("View All", fontSize = 12.sp)
                    }
                }
            }

            items(pendingOrders) { order ->
                PendingOrderCompactCard(
                    order = order,
                    clockMs = clockMs,
                    onAccept = { ordersViewModel.promptAcceptOrder(order) },
                    onReject = { ordersViewModel.promptRejectOrder(order) }
                )
            }
        }

        // 6. Active In-Progress Summary
        item {
            val inProgressCount = orders.count {
                it.status == OrderRequestStatus.ACCEPTED && it.orderStatus != OrderStatus.COMPLETED
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = Slate100)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.DeliveryDining,
                            contentDescription = null,
                            tint = EmeraldPrimary,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "$inProgressCount Orders in Preparation / Transit",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = Slate900
                            )
                            Text(
                                text = "QuickMeds rider fleet assigned & tracking",
                                style = MaterialTheme.typography.bodySmall,
                                color = Slate500,
                                fontSize = 11.sp
                            )
                        }
                    }
                    Button(
                        onClick = onNavigateToOrders,
                        colors = ButtonDefaults.buttonColors(containerColor = Slate900),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(text = "Manage", fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
fun KpiStatCard(
    modifier: Modifier = Modifier,
    title: String,
    value: String,
    subtitle: String,
    icon: ImageVector,
    iconTint: Color,
    iconBg: Color,
    cardContainerColor: Color = PureWhite,
    highlightBorder: Boolean = false
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = cardContainerColor),
        border = if (highlightBorder) {
            androidx.compose.foundation.BorderStroke(1.5.dp, EmeraldPrimary)
        } else {
            androidx.compose.foundation.BorderStroke(1.dp, Slate200)
        }
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodySmall,
                    color = Slate700,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1
                )
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(iconBg),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = Slate900
            )

            Spacer(modifier = Modifier.height(2.dp))

            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = Slate500,
                fontSize = 11.sp
            )
        }
    }
}

@Composable
fun PendingOrderCompactCard(
    order: Order,
    clockMs: Long,
    onAccept: () -> Unit,
    onReject: () -> Unit
) {
    val remainingSec = order.getRemainingSeconds(clockMs)
    val urgency = order.getUrgencyLevel(clockMs)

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

    val mins = remainingSec / 60
    val secs = remainingSec % 60

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = PureWhite),
        border = androidx.compose.foundation.BorderStroke(
            if (urgency == UrgencyLevel.URGENT) 1.5.dp else 1.dp,
            if (urgency == UrgencyLevel.URGENT) RedUrgent else Slate200
        )
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = order.orderId,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Slate900
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "• ${order.customerArea} (${order.distanceKm} km)",
                        style = MaterialTheme.typography.bodySmall,
                        color = Slate500
                    )
                }

                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = badgeBg
                ) {
                    Text(
                        text = if (remainingSec > 0) "%02d:%02d".format(mins, secs) else "EXPIRED",
                        color = badgeColor,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "${order.items.size} Items: " + order.items.joinToString(", ") { "${it.quantityRequested}x ${it.medicineName}" },
                style = MaterialTheme.typography.bodyMedium,
                color = Slate700,
                maxLines = 2
            )

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Net Payout (90%)",
                        style = MaterialTheme.typography.labelSmall,
                        color = Slate500
                    )
                    Text(
                        text = "₹${"%.2f".format(order.estimatedTotal * 0.90)}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = EmeraldDark
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onReject,
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(text = "Decline", color = RedUrgent, fontSize = 12.sp)
                    }

                    Button(
                        onClick = onAccept,
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Text(text = "Accept", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}
