package com.quickmeds24.pharmacy.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.IntegrationInstructions
import androidx.compose.material.icons.filled.Payment
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.quickmeds24.pharmacy.data.api.PartnerApiClient
import com.quickmeds24.pharmacy.data.model.SoftwareVendor
import com.quickmeds24.pharmacy.util.PartnerFileUploader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.quickmeds24.pharmacy.ui.theme.EmeraldBackground
import com.quickmeds24.pharmacy.ui.theme.EmeraldContainer
import com.quickmeds24.pharmacy.ui.theme.EmeraldDark
import com.quickmeds24.pharmacy.ui.theme.EmeraldPrimary
import com.quickmeds24.pharmacy.ui.theme.PureWhite
import com.quickmeds24.pharmacy.ui.theme.Slate100
import com.quickmeds24.pharmacy.ui.theme.Slate200
import com.quickmeds24.pharmacy.ui.theme.Slate50
import com.quickmeds24.pharmacy.ui.theme.Slate500
import com.quickmeds24.pharmacy.ui.theme.Slate700
import com.quickmeds24.pharmacy.ui.theme.Slate900
import com.quickmeds24.pharmacy.ui.viewmodel.ProfileViewModel

@Composable
fun ProfileScreen(
    profileViewModel: ProfileViewModel,
    modifier: Modifier = Modifier
) {
    val profile by profileViewModel.profile.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var showEditUpiDialog by remember { mutableStateOf(false) }
    var inputUpiId by remember(profile) { mutableStateOf(profile?.upiId ?: "") }
    var inputHolderName by remember(profile) { mutableStateOf(profile?.upiHolderName ?: "") }

    var isUploadingStock by remember { mutableStateOf(false) }
    var stockUploadStatus by remember { mutableStateOf<String?>(null) }
    var isUploadingLicence by remember { mutableStateOf(false) }
    var licenceUploadStatus by remember { mutableStateOf<String?>(null) }

    val stockSheetPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                isUploadingStock = true
                stockUploadStatus = null
                try {
                    val res = withContext(Dispatchers.IO) {
                        val part = PartnerFileUploader.uriToMultipartPart(context, uri)
                            ?: throw IllegalStateException("Unable to read selected file.")
                        PartnerApiClient.api.uploadStockSheet(part)
                    }
                    stockUploadStatus = "Uploaded ${res.importedCount}/${res.totalRows} medicines (${res.matchedWithPhotos} matched with HD photos!)"
                } catch (e: Exception) {
                    stockUploadStatus = "Upload failed: ${e.message ?: "check .csv / .xlsx format"}"
                } finally {
                    isUploadingStock = false
                }
            }
        }
    }

    val licenceDocPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                isUploadingLicence = true
                licenceUploadStatus = null
                try {
                    val res = withContext(Dispatchers.IO) {
                        val part = PartnerFileUploader.uriToMultipartPart(context, uri)
                            ?: throw IllegalStateException("Unable to read selected file.")
                        PartnerApiClient.api.uploadLicence(part)
                    }
                    licenceUploadStatus = "Uploaded: ${res.fileName}"
                } catch (e: Exception) {
                    licenceUploadStatus = "Upload failed: ${e.message ?: "try JPG/PNG/PDF"}"
                } finally {
                    isUploadingLicence = false
                }
            }
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(Slate50),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Online / Offline Store Toggle Banner
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (profile?.isOnline == true) EmeraldBackground else Slate100
                ),
                border = androidx.compose.foundation.BorderStroke(
                    1.dp,
                    if (profile?.isOnline == true) EmeraldPrimary.copy(alpha = 0.4f) else Slate200
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(if (profile?.isOnline == true) EmeraldPrimary else Slate500)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (profile?.isOnline == true) "Store is ONLINE & Accepting Orders" else "Store is OFFLINE (Paused)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (profile?.isOnline == true) EmeraldDark else Slate700
                            )
                        }
                        Text(
                            text = if (profile?.isOnline == true) "QuickMeds customers within 5 km can place orders" else "No new orders will be routed until turned back online",
                            style = MaterialTheme.typography.bodySmall,
                            color = Slate500,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }

                    Switch(
                        checked = profile?.isOnline == true,
                        onCheckedChange = { profileViewModel.toggleOnlineStatus(it) },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = PureWhite,
                            checkedTrackColor = EmeraldPrimary
                        )
                    )
                }
            }
        }

        // 1b. Upload Stock Sheet (CSV / Excel) & Drug Licence Certificate
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = PureWhite),
                border = androidx.compose.foundation.BorderStroke(1.dp, Slate200)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Inventory & Documents",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = Slate900
                    )
                    Text(
                        text = "Upload your Excel/CSV medicine sheet — items auto-match against 116k+ Indian brands with HD photos & compositions.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Slate500,
                        fontSize = 11.sp
                    )

                    Button(
                        enabled = !isUploadingStock,
                        onClick = {
                            stockSheetPicker.launch(
                                arrayOf(
                                    "text/csv",
                                    "text/comma-separated-values",
                                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                    "application/vnd.ms-excel",
                                    "*/*"
                                )
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (isUploadingStock) {
                            CircularProgressIndicator(color = PureWhite, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Importing stock sheet…")
                        } else {
                            Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Upload Stock Sheet (.xlsx / .csv)", fontWeight = FontWeight.Bold)
                        }
                    }

                    stockUploadStatus?.let { msg ->
                        Text(
                            text = msg,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (msg.startsWith("Uploaded")) EmeraldDark else androidx.compose.ui.graphics.Color(0xFFB91C1C)
                        )
                    }

                    OutlinedButton(
                        enabled = !isUploadingLicence,
                        onClick = { licenceDocPicker.launch(arrayOf("image/*", "application/pdf")) },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (isUploadingLicence) {
                            CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Uploading certificate…")
                        } else {
                            Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp), tint = EmeraldPrimary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Upload / Update Drug Licence (20B/21B)", color = EmeraldDark)
                        }
                    }

                    licenceUploadStatus?.let { msg ->
                        Text(
                            text = msg,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (msg.startsWith("Uploaded")) EmeraldDark else androidx.compose.ui.graphics.Color(0xFFB91C1C)
                        )
                    }
                }
            }
        }

        // 2. Direct UPI Payout Setup
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = PureWhite),
                border = androidx.compose.foundation.BorderStroke(1.dp, Slate200)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(EmeraldContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Payment,
                                    contentDescription = null,
                                    tint = EmeraldPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "Direct UPI Settlement (90%)",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Slate900
                                )
                                Text(
                                    text = "Daily automated payout to your business UPI",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Slate500,
                                    fontSize = 11.sp
                                )
                            }
                        }

                        IconButton(onClick = {
                            inputUpiId = profile?.upiId ?: ""
                            inputHolderName = profile?.upiHolderName ?: ""
                            showEditUpiDialog = true
                        }) {
                            Icon(imageVector = Icons.Default.Edit, contentDescription = "Edit UPI", tint = Slate700)
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Slate100,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = profile?.upiId ?: "quickmeds.care@okhdfcbank",
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = Slate900
                                )
                                Text(
                                    text = profile?.upiHolderName ?: "QuickMeds Care Chemist Pvt Ltd",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Slate500
                                )
                            }

                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = EmeraldBackground,
                                border = androidx.compose.foundation.BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.5f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(imageVector = Icons.Default.Verified, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(text = "VERIFIED", color = EmeraldDark, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. Software Vendor ERP Integration
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = PureWhite),
                border = androidx.compose.foundation.BorderStroke(1.dp, Slate200)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Slate100),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.IntegrationInstructions,
                                contentDescription = null,
                                tint = Slate900,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Software Vendor ERP Connector",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = Slate900
                            )
                            Text(
                                text = "Automate bills & sync with your pharmacy counter",
                                style = MaterialTheme.typography.bodySmall,
                                color = Slate500,
                                fontSize = 11.sp
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SoftwareVendor.entries.forEach { vendor ->
                            val isSelected = (profile?.activeSoftwareVendor == vendor)
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { profileViewModel.selectSoftwareVendor(vendor) },
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSelected) EmeraldBackground else Slate100,
                                border = androidx.compose.foundation.BorderStroke(
                                    1.dp,
                                    if (isSelected) EmeraldPrimary else Slate200
                                )
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    RadioButton(
                                        selected = isSelected,
                                        onClick = { profileViewModel.selectSoftwareVendor(vendor) },
                                        colors = RadioButtonDefaults.colors(selectedColor = EmeraldPrimary)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Column {
                                        Text(
                                            text = vendor.displayName,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Slate900
                                        )
                                        Text(
                                            text = vendor.description,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Slate500,
                                            fontSize = 11.sp
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 4. Pharmacy License & Legal Credentials Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = PureWhite),
                border = androidx.compose.foundation.BorderStroke(1.dp, Slate200)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Store Details & Legal License",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = Slate900
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    DetailItem("Store Name", profile?.storeName ?: "QuickMeds Care Chemist")
                    DetailItem("Partner Store Code", profile?.partnerCode ?: "QM-KA-BLR-104")
                    DetailItem("Drug License 20B/21B", profile?.drugLicenseNumber ?: "KA-BLR-20B-184920 / 21B-184921")
                    DetailItem("GSTIN", profile?.gstin ?: "29AABCU9603R1ZM")
                    DetailItem("Pharmacist In-Charge", profile?.contactPerson ?: "Ramesh Gupta")
                    DetailItem("Phone", profile?.contactPhone ?: "+91 98450 12345")
                    DetailItem("Address", profile?.address ?: "Shop #4, Koramangala 4th Block, Bengaluru")
                }
            }
        }

        // 5. 10% Flat Commission Policy Guarantee
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = EmeraldBackground),
                border = androidx.compose.foundation.BorderStroke(1.dp, EmeraldContainer)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(imageVector = Icons.Default.VerifiedUser, contentDescription = null, tint = EmeraldDark)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "QuickMeds24 Partner Commission Policy",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = EmeraldDark
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = "• Flat 10% Platform fee on completed orders.\n" +
                                "• Zero listing or software subscription charges.\n" +
                                "• 90% direct payout transferred daily to your registered UPI ID.\n" +
                                "• Dedicated pharmacy partner helpline: +91 80 4000 2400.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Slate700,
                        lineHeight = 18.sp
                    )
                }
            }
        }
    }

    // Edit UPI ID Dialog
    if (showEditUpiDialog) {
        Dialog(onDismissRequest = { showEditUpiDialog = false }) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp)),
                color = PureWhite
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text(
                        text = "Update Payout UPI ID",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Slate900
                    )
                    Text(
                        text = "All future 90% order payouts will be settled here",
                        style = MaterialTheme.typography.bodySmall,
                        color = Slate500
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    OutlinedTextField(
                        value = inputUpiId,
                        onValueChange = { inputUpiId = it },
                        label = { Text("UPI ID / VPA") },
                        placeholder = { Text("e.g. pharmacy@okhdfcbank") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    OutlinedTextField(
                        value = inputHolderName,
                        onValueChange = { inputHolderName = it },
                        label = { Text("Registered Business / Holder Name") },
                        placeholder = { Text("e.g. QuickMeds Care Chemist") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )

                    Spacer(modifier = Modifier.height(18.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { showEditUpiDialog = false },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text("Cancel")
                        }
                        Button(
                            onClick = {
                                if (inputUpiId.isNotBlank()) {
                                    profileViewModel.saveUpiId(inputUpiId, inputHolderName)
                                    showEditUpiDialog = false
                                }
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
                        ) {
                            Text("Save UPI")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DetailItem(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, style = MaterialTheme.typography.bodySmall, color = Slate500, modifier = Modifier.weight(1f))
        Text(text = value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = Slate900, modifier = Modifier.weight(1.5f))
    }
}
