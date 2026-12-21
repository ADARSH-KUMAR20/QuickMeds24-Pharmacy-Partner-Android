package com.quickmeds24.pharmacy.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ListAlt
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.outlined.ListAlt
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.quickmeds24.pharmacy.data.api.PartnerTokenManager
import com.quickmeds24.pharmacy.ui.components.UberIncomingOrderOverlay
import com.quickmeds24.pharmacy.ui.theme.EmeraldBackground
import com.quickmeds24.pharmacy.ui.theme.EmeraldDark
import com.quickmeds24.pharmacy.ui.theme.EmeraldPrimary
import com.quickmeds24.pharmacy.ui.theme.PureWhite
import com.quickmeds24.pharmacy.ui.theme.RedUrgent
import com.quickmeds24.pharmacy.ui.theme.Slate500
import com.quickmeds24.pharmacy.ui.theme.Slate700
import com.quickmeds24.pharmacy.ui.theme.Slate900
import com.quickmeds24.pharmacy.ui.viewmodel.OrdersViewModel
import com.quickmeds24.pharmacy.ui.viewmodel.ProfileViewModel
import com.quickmeds24.pharmacy.util.OrderAlertManager

enum class NavigationTab(
    val title: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    DASHBOARD("Dashboard", Icons.Filled.Dashboard, Icons.Outlined.Dashboard),
    ORDERS("Orders", Icons.AutoMirrored.Filled.ListAlt, Icons.AutoMirrored.Outlined.ListAlt),
    PROFILE("Profile", Icons.Filled.Person, Icons.Outlined.Person)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    ordersViewModel: OrdersViewModel = viewModel(),
    profileViewModel: ProfileViewModel = viewModel(),
    initialTab: NavigationTab = NavigationTab.DASHBOARD,
    onLogout: () -> Unit = {}
) {
    val context = LocalContext.current
    var currentTab by remember(initialTab) { mutableStateOf(initialTab) }

    val pendingCount by ordersViewModel.pendingCount.collectAsState()
    val profile by profileViewModel.profile.collectAsState()
    val orderToConfirm by ordersViewModel.orderToConfirm.collectAsState()
    val orderToReject by ordersViewModel.orderToReject.collectAsState()
    val incomingUberAlert by ordersViewModel.incomingUberAlert.collectAsState()
    val clockMs by ordersViewModel.currentClockMs.collectAsState()

    // Request notification permission on Android 13+ (API 33+)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val permissionLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestPermission(),
            onResult = { /* permission result handled */ }
        )
        LaunchedEffect(Unit) {
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    // Initialize notification channels, start background counter service & live polling
    LaunchedEffect(Unit) {
        OrderAlertManager.initChannel(context)
        try {
            com.quickmeds24.pharmacy.service.PharmacyForegroundService.start(context)
        } catch (_: Exception) {
        }
        ordersViewModel.startLiveOrderPolling(context)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(EmeraldPrimary),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "QM+",
                                color = PureWhite,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 12.sp
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "QuickMeds",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Slate900
                                )
                                Text(
                                    text = "24",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = EmeraldPrimary
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = EmeraldBackground
                                ) {
                                    Text(
                                        text = "PARTNER",
                                        color = EmeraldDark,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(
                                text = profile?.storeName ?: "Care Chemist",
                                style = MaterialTheme.typography.bodySmall,
                                color = Slate500,
                                fontSize = 11.sp
                            )
                        }
                    }
                },
                actions = {
                    // Online switch
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(end = 8.dp)
                    ) {
                        Switch(
                            checked = profile?.isOnline == true,
                            onCheckedChange = { profileViewModel.toggleOnlineStatus(it) },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = PureWhite,
                                checkedTrackColor = EmeraldPrimary
                            )
                        )
                    }

                    IconButton(onClick = {
                        ordersViewModel.refresh()
                        profileViewModel.refresh()
                    }) {
                        Icon(imageVector = Icons.Default.Refresh, contentDescription = "Refresh", tint = Slate700)
                    }

                    IconButton(onClick = {
                        OrderAlertManager.stopAlertSoundAndVibration(context)
                        OrderAlertManager.clearAlertedCache()
                        try {
                            com.quickmeds24.pharmacy.service.PharmacyForegroundService.stop(context)
                        } catch (_: Exception) {
                        }
                        PartnerTokenManager.clear()
                        onLogout()
                    }) {
                        Icon(imageVector = Icons.AutoMirrored.Filled.Logout, contentDescription = "Sign Out", tint = RedUrgent)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = PureWhite
                )
            )
        },
        bottomBar = {
            NavigationBar(
                containerColor = PureWhite,
                tonalElevation = 8.dp
            ) {
                NavigationTab.entries.forEach { tab ->
                    val isSelected = currentTab == tab
                    NavigationBarItem(
                        selected = isSelected,
                        onClick = { currentTab = tab },
                        icon = {
                            if (tab == NavigationTab.ORDERS && pendingCount > 0) {
                                BadgedBox(badge = {
                                    Badge(containerColor = RedUrgent) {
                                        Text(text = "$pendingCount", color = PureWhite)
                                    }
                                }) {
                                    Icon(
                                        imageVector = if (isSelected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.title
                                    )
                                }
                            } else {
                                Icon(
                                    imageVector = if (isSelected) tab.selectedIcon else tab.unselectedIcon,
                                    contentDescription = tab.title
                                )
                            }
                        },
                        label = { Text(text = tab.title, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = EmeraldPrimary,
                            selectedTextColor = EmeraldPrimary,
                            indicatorColor = EmeraldBackground,
                            unselectedIconColor = Slate500,
                            unselectedTextColor = Slate500
                        )
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (currentTab) {
                NavigationTab.DASHBOARD -> {
                    DashboardScreen(
                        ordersViewModel = ordersViewModel,
                        onNavigateToOrders = { currentTab = NavigationTab.ORDERS }
                    )
                }
                NavigationTab.ORDERS -> {
                    LiveOrdersScreen(ordersViewModel = ordersViewModel)
                }
                NavigationTab.PROFILE -> {
                    ProfileScreen(profileViewModel = profileViewModel)
                }
            }
        }
    }

    // 1. Uber-Style Fullscreen Incoming Order Alert
    incomingUberAlert?.let { order ->
        UberIncomingOrderOverlay(
            order = order,
            clockMs = clockMs,
            onAccept = {
                ordersViewModel.acceptFromUberAlert(order, context)
            },
            onDecline = {
                ordersViewModel.declineFromUberAlert(order, context)
            }
        )
    }

    // 2. Accept Quantity Confirmation Dialog
    orderToConfirm?.let { order ->
        OrderConfirmationDialog(
            order = order,
            onConfirm = { items ->
                ordersViewModel.confirmAccept(order.id, items, context)
            },
            onDismiss = {
                ordersViewModel.dismissAcceptDialog()
            }
        )
    }

    // 3. Reject Dialog
    orderToReject?.let { order ->
        RejectOrderDialog(
            order = order,
            onConfirmReject = { reason ->
                ordersViewModel.confirmReject(order.id, reason, context)
            },
            onDismiss = {
                ordersViewModel.dismissRejectDialog()
            }
        )
    }
}
