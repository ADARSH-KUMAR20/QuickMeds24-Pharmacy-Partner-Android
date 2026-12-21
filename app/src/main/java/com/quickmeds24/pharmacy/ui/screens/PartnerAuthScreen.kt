package com.quickmeds24.pharmacy.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.quickmeds24.pharmacy.data.api.ApiConfig
import com.quickmeds24.pharmacy.data.api.PartnerApiClient
import com.quickmeds24.pharmacy.data.api.PartnerLoginRequest
import com.quickmeds24.pharmacy.data.api.PartnerRegisterRequest
import com.quickmeds24.pharmacy.data.api.PartnerTokenManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun PartnerAuthScreen(
    onAuthenticated: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    var isRegisterTab by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    // Login state (prefill Alpha 1 Pharma Metro test account via 1-tap button)
    var loginPhone by remember { mutableStateOf("") }
    var loginPin by remember { mutableStateOf("") }

    // Register state
    var regPharmacyName by remember { mutableStateOf("") }
    var regBranch by remember { mutableStateOf("Alpha 1 Metro") }
    var regOwnerName by remember { mutableStateOf("") }
    var regPhone by remember { mutableStateOf("") }
    var regEmail by remember { mutableStateOf("") }
    var regPin by remember { mutableStateOf("") }
    var regDl by remember { mutableStateOf("") }
    var regAddress by remember { mutableStateOf("Near Alpha 1 Metro Station, Greater Noida - 201310") }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFFF7F8FA))
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Spacer(modifier = Modifier.height(12.dp))

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = "QuickMeds24 Partner",
                fontSize = 24.sp,
                fontWeight = FontWeight.Black,
                color = Color(0xFF18181B)
            )
            Text(
                text = "Alpha 1 Metro • Live Order Accept & Shiprocket Dispatch",
                fontSize = 12.sp,
                color = Color(0xFF64748B)
            )
            Text(
                text = "Env: ${ApiConfig.environment.envName} • ${ApiConfig.apiBaseUrl}",
                fontSize = 10.sp,
                color = Color(0xFF0F766E),
                fontWeight = FontWeight.Medium
            )
        }

        // Toggle Tabs: Login | Register
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFFE2E8F0))
                .padding(4.dp)
        ) {
            listOf(false to "Partner Login", true to "Register Store").forEach { (isReg, label) ->
                val selected = isRegisterTab == isReg
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (selected) Color.White else Color.Transparent)
                        .clickable {
                            isRegisterTab = isReg
                            errorMsg = null
                        }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        fontSize = 13.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) Color(0xFF18181B) else Color(0xFF64748B)
                    )
                }
            }
        }

        if (!isRegisterTab) {
            // LOGIN FORM
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, Color(0xFFE2E8F0), RoundedCornerShape(18.dp))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedTextField(
                        value = loginPhone,
                        onValueChange = { loginPhone = it; errorMsg = null },
                        label = { Text("Phone Number") },
                        placeholder = { Text("+91 97980 61655") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = loginPin,
                        onValueChange = { loginPin = it; errorMsg = null },
                        label = { Text("PIN / Password") },
                        placeholder = { Text("123456") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    // 1-Tap Quick Fill for Alpha 1 Pharma Metro test account
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFFF0FDFA))
                            .border(1.dp, Color(0xFF10B981).copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                            .clickable {
                                loginPhone = "+919798061655"
                                loginPin = "123456"
                                errorMsg = null
                            }
                            .padding(10.dp)
                    ) {
                        Text(
                            text = "Tap to fill Alpha 1 Pharma Metro: +91 97980 61655 / 123456",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF115E59)
                        )
                    }

                    Button(
                        enabled = !isLoading && loginPhone.isNotBlank() && loginPin.isNotBlank(),
                        onClick = {
                            scope.launch {
                                isLoading = true
                                errorMsg = null
                                try {
                                    val res = withContext(Dispatchers.IO) {
                                        PartnerApiClient.api.login(
                                            PartnerLoginRequest(loginPhone.trim(), loginPin.trim())
                                        )
                                    }
                                    PartnerTokenManager.saveSession(
                                        accessToken = res.accessToken,
                                        refreshToken = res.refreshToken,
                                        pharmacyId = res.pharmacy.id,
                                        pharmacyName = res.pharmacy.name,
                                        pharmacyBranch = res.pharmacy.branch,
                                        pharmacyPhone = res.pharmacy.phone
                                    )
                                    onAuthenticated()
                                } catch (e: Exception) {
                                    errorMsg = e.message ?: "Login failed"
                                } finally {
                                    isLoading = false
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0F766E)),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                        } else {
                            Text("Sign In & Go Online", fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        } else {
            // REGISTER NEW PHARMACY FORM
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, Color(0xFFE2E8F0), RoundedCornerShape(18.dp))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(value = regPharmacyName, onValueChange = { regPharmacyName = it }, label = { Text("Pharmacy Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = regBranch, onValueChange = { regBranch = it }, label = { Text("Branch / Landmark") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = regOwnerName, onValueChange = { regOwnerName = it }, label = { Text("Owner Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = regPhone, onValueChange = { regPhone = it }, label = { Text("Phone (+91...)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = regEmail, onValueChange = { regEmail = it }, label = { Text("Email") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email), singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = regDl, onValueChange = { regDl = it }, label = { Text("Drug Licence Number") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = regAddress, onValueChange = { regAddress = it }, label = { Text("Store Address") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = regPin, onValueChange = { regPin = it }, label = { Text("PIN / Password (min 4)") }, visualTransformation = PasswordVisualTransformation(), singleLine = true, modifier = Modifier.fillMaxWidth())

                    Button(
                        enabled = !isLoading && regPharmacyName.isNotBlank() && regPhone.isNotBlank() && regEmail.isNotBlank() && regDl.isNotBlank() && regPin.length >= 4,
                        onClick = {
                            scope.launch {
                                isLoading = true
                                errorMsg = null
                                try {
                                    val res = withContext(Dispatchers.IO) {
                                        PartnerApiClient.api.register(
                                            PartnerRegisterRequest(
                                                pharmacyName = regPharmacyName.trim(),
                                                branch = regBranch.trim(),
                                                ownerName = regOwnerName.ifBlank { regPharmacyName }.trim(),
                                                phone = regPhone.trim(),
                                                email = regEmail.trim(),
                                                password = regPin.trim(),
                                                drugLicenceNumber = regDl.trim(),
                                                address = regAddress.trim(),
                                                latitude = 28.4731,
                                                longitude = 77.5100
                                            )
                                        )
                                    }
                                    PartnerTokenManager.saveSession(
                                        accessToken = res.accessToken,
                                        refreshToken = res.refreshToken,
                                        pharmacyId = res.pharmacy.id,
                                        pharmacyName = res.pharmacy.name,
                                        pharmacyBranch = res.pharmacy.branch,
                                        pharmacyPhone = res.pharmacy.phone
                                    )
                                    onAuthenticated()
                                } catch (e: Exception) {
                                    errorMsg = e.message ?: "Registration failed"
                                } finally {
                                    isLoading = false
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0F766E)),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                        } else {
                            Text("Register Pharmacy & Go Live", fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        if (!errorMsg.isNullOrBlank()) {
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFFEE2E2)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = errorMsg ?: "",
                    fontSize = 12.sp,
                    color = Color(0xFF991B1B),
                    modifier = Modifier.padding(12.dp)
                )
            }
        }
    }
}

