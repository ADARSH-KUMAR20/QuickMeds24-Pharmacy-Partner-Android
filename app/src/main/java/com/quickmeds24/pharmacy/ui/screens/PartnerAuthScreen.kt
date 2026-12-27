package com.quickmeds24.pharmacy.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.quickmeds24.pharmacy.data.api.ApiConfig
import com.quickmeds24.pharmacy.data.api.PartnerApiClient
import com.quickmeds24.pharmacy.data.api.PartnerEmailSendOtpRequest
import com.quickmeds24.pharmacy.data.api.PartnerEmailVerifyOtpRequest
import com.quickmeds24.pharmacy.data.api.PartnerLoginRequest
import com.quickmeds24.pharmacy.data.api.PartnerRegisterRequest
import com.quickmeds24.pharmacy.data.api.PartnerTokenManager
import com.quickmeds24.pharmacy.util.FirebasePhoneAuthHelper
import com.quickmeds24.pharmacy.util.PartnerFileUploader
import com.quickmeds24.pharmacy.util.PartnerLocationHelper
import com.quickmeds24.pharmacy.util.PickedLocation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

// Flip to true when Firebase Blaze / SMS OTP provider is ready
private const val REQUIRE_PHONE_OTP = false

private fun Context.findPartnerActivity(): Activity? {
    var ctx: Context? = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}

@Composable
fun PartnerAuthScreen(
    onAuthenticated: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isRegisterTab by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    // Login state (Email OTP default + optional Phone/PIN fallback)
    var useEmailOtpLogin by remember { mutableStateOf(true) }
    var loginEmail by remember { mutableStateOf("") }
    var loginOtp by remember { mutableStateOf("") }
    var loginOtpSent by remember { mutableStateOf(false) }
    var loginPhone by remember { mutableStateOf("") }
    var loginPin by remember { mutableStateOf("") }

    // Register state
    var regPharmacyName by remember { mutableStateOf("") }
    var regBranch by remember { mutableStateOf("") }
    var regOwnerName by remember { mutableStateOf("") }
    var regPhone by remember { mutableStateOf("") }
    var regPhoneOtp by remember { mutableStateOf("") }
    var regPhoneOtpSent by remember { mutableStateOf(false) }
    var regPhoneVerified by remember { mutableStateOf(false) }
    var regPhoneIdToken by remember { mutableStateOf<String?>(null) }
    var isPhoneBusy by remember { mutableStateOf(false) }
    var regEmail by remember { mutableStateOf("") }
    var regEmailOtp by remember { mutableStateOf("") }
    var regOtpSent by remember { mutableStateOf(false) }
    var regEmailVerified by remember { mutableStateOf(false) }
    var regPin by remember { mutableStateOf("") }
    var regDl by remember { mutableStateOf("") }
    var regUpi by remember { mutableStateOf("") }
    var infoMsg by remember { mutableStateOf<String?>(null) }

    fun extractPartnerError(e: Throwable, fallback: String): String {
        if (e is retrofit2.HttpException) {
            val raw = try { e.response()?.errorBody()?.string() } catch (_: Exception) { null }
            if (!raw.isNullOrBlank()) {
                try {
                    val obj = org.json.JSONObject(raw)
                    val m = obj.opt("message")
                    if (m is org.json.JSONArray && m.length() > 0) return m.optString(0)
                    if (m is String && m.isNotBlank()) return m
                } catch (_: Exception) {}
            }
        }
        return e.message?.takeIf { it.isNotBlank() } ?: fallback
    }

    // Location Picker state
    var regAddress by remember { mutableStateOf("") }
    var regCity by remember { mutableStateOf("Greater Noida") }
    var regState by remember { mutableStateOf("Uttar Pradesh") }
    var regPincode by remember { mutableStateOf("201310") }
    var regLat by remember { mutableStateOf(28.4731) }
    var regLng by remember { mutableStateOf(77.5100) }
    var locationQuery by remember { mutableStateOf("") }
    var locationSuggestions by remember { mutableStateOf<List<PickedLocation>>(emptyList()) }
    var isLocating by remember { mutableStateOf(false) }

    // Auto-suggest matching places (including "alpha1 metro") as the partner types
    LaunchedEffect(locationQuery) {
        val q = locationQuery.trim()
        if (q.length < 2) {
            locationSuggestions = emptyList()
            return@LaunchedEffect
        }
        kotlinx.coroutines.delay(300)
        locationSuggestions = PartnerLocationHelper.searchAddress(context, q)
    }

    // Drug Licence / Certificate upload state
    var licenceUri by remember { mutableStateOf<Uri?>(null) }
    var licenceFileName by remember { mutableStateOf<String?>(null) }

    val licencePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            licenceUri = uri
            licenceFileName = PartnerFileUploader.getDisplayName(context, uri)
        }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            scope.launch {
                isLocating = true
                val picked = PartnerLocationHelper.getCurrentLocation(context)
                isLocating = false
                if (picked != null) {
                    regAddress = picked.addressLine
                    regCity = picked.city
                    regState = picked.state
                    regPincode = picked.pincode
                    regLat = picked.latitude
                    regLng = picked.longitude
                    locationSuggestions = emptyList()
                    errorMsg = null
                } else {
                    errorMsg = "Could not read current GPS location. Try searching your address below."
                }
            }
        } else {
            errorMsg = "Location permission denied. Search your address instead."
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFFF7F8FA))
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Spacer(modifier = Modifier.height(10.dp))

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = "QuickMeds24 Partner",
                fontSize = 24.sp,
                fontWeight = FontWeight.Black,
                color = Color(0xFF18181B)
            )
            Text(
                text = "Live Order Accept • FCM Wakeup Alerts • Shiprocket Dispatch",
                fontSize = 12.sp,
                color = Color(0xFF64748B)
            )
            Text(
                text = "Server: ${ApiConfig.apiBaseUrl}",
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
            // LOGIN FORM (Live Email OTP default + optional Phone/PIN)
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
                    if (useEmailOtpLogin) {
                        OutlinedTextField(
                            value = loginEmail,
                            onValueChange = {
                                loginEmail = it
                                loginOtpSent = false
                                loginOtp = ""
                                errorMsg = null
                                infoMsg = null
                            },
                            label = { Text("Registered Business Email") },
                            placeholder = { Text("pharmacy@example.com") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (loginOtpSent) {
                            OutlinedTextField(
                                value = loginOtp,
                                onValueChange = { loginOtp = it.filter { c -> c.isDigit() }.take(6); errorMsg = null },
                                label = { Text("6-Digit Email OTP") },
                                placeholder = { Text("Enter OTP from inbox") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        Button(
                            enabled = !isLoading && loginEmail.contains("@") && (!loginOtpSent || loginOtp.length == 6),
                            onClick = {
                                scope.launch {
                                    isLoading = true
                                    errorMsg = null
                                    infoMsg = null
                                    try {
                                        if (!loginOtpSent) {
                                            withContext(Dispatchers.IO) {
                                                PartnerApiClient.api.sendEmailOtp(
                                                    PartnerEmailSendOtpRequest(
                                                        email = loginEmail.trim().lowercase(),
                                                        mode = "LOGIN"
                                                    )
                                                )
                                            }
                                            loginOtpSent = true
                                            infoMsg = "6-digit OTP sent to ${loginEmail.trim().lowercase()}. Check inbox/spam."
                                        } else {
                                            val res = withContext(Dispatchers.IO) {
                                                PartnerApiClient.api.verifyEmailOtpLogin(
                                                    PartnerEmailVerifyOtpRequest(
                                                        email = loginEmail.trim().lowercase(),
                                                        otp = loginOtp.trim(),
                                                        mode = "LOGIN"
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
                                        }
                                    } catch (e: Exception) {
                                        errorMsg = extractPartnerError(e, "Email OTP failed. Please try again.")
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
                                Text(
                                    if (loginOtpSent) "Verify OTP & Go Online" else "Send Login OTP",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    } else {
                        OutlinedTextField(
                            value = loginPhone,
                            onValueChange = { loginPhone = it; errorMsg = null },
                            label = { Text("Registered Phone Number") },
                            placeholder = { Text("+91 98765 43210") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = loginPin,
                            onValueChange = { loginPin = it; errorMsg = null },
                            label = { Text("PIN / Password") },
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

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
                                        errorMsg = extractPartnerError(e, "Login failed. Check phone & PIN.")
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

                    TextButton(
                        onClick = {
                            useEmailOtpLogin = !useEmailOtpLogin
                            errorMsg = null
                            infoMsg = null
                        },
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    ) {
                        Text(
                            if (useEmailOtpLogin) "Use Phone & PIN instead" else "Use Live Email OTP instead",
                            color = Color(0xFF0F766E),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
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
                    Text("Store Details", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0F172A))
                    OutlinedTextField(value = regPharmacyName, onValueChange = { regPharmacyName = it }, label = { Text("Pharmacy Name *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = regBranch, onValueChange = { regBranch = it }, label = { Text("Branch / Area (e.g. Alpha 1)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = regOwnerName, onValueChange = { regOwnerName = it }, label = { Text("Owner / Pharmacist Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    val phoneDigitsInline = regPhone.filter { it.isDigit() }.takeLast(10)
                    val phoneValidInline = phoneDigitsInline.length == 10 && phoneDigitsInline.first() in '6'..'9'
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = regPhone,
                            onValueChange = {
                                val cleaned = it.filter { c -> c.isDigit() || c == '+' }.take(13)
                                if (cleaned != regPhone) {
                                    regPhone = cleaned
                                    regPhoneVerified = false
                                    regPhoneIdToken = null
                                    regPhoneOtpSent = false
                                    regPhoneOtp = ""
                                }
                            },
                            label = { Text("Mobile Number (10-digit) *") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        if (REQUIRE_PHONE_OTP) {
                            if (regPhoneVerified) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0xFFDCFCE7))
                                    .padding(horizontal = 10.dp, vertical = 12.dp)
                            ) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF166534), modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Verified", color = Color(0xFF166534), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        } else {
                            Button(
                                enabled = !isLoading && !isPhoneBusy && phoneValidInline,
                                onClick = {
                                    val activity = context.findPartnerActivity()
                                    if (activity == null) {
                                        errorMsg = "Unable to open phone verification screen."
                                        return@Button
                                    }
                                    isPhoneBusy = true
                                    errorMsg = null
                                    infoMsg = null
                                    val e164 = "+91$phoneDigitsInline"
                                    FirebasePhoneAuthHelper.sendOtp(
                                        activity = activity,
                                        e164Phone = e164,
                                        isResend = regPhoneOtpSent,
                                        onCodeSent = {
                                            isPhoneBusy = false
                                            regPhoneOtpSent = true
                                            infoMsg = "SMS OTP sent to $e164. Enter the 6-digit code below."
                                        },
                                        onAutoVerified = { idToken ->
                                            isPhoneBusy = false
                                            regPhoneVerified = true
                                            regPhoneIdToken = idToken
                                            regPhoneOtpSent = false
                                            infoMsg = "Mobile number verified!"
                                        },
                                        onError = { msg ->
                                            isPhoneBusy = false
                                            errorMsg = msg
                                        }
                                    )
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0F766E)),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp)
                            ) {
                                if (isPhoneBusy) {
                                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(14.dp))
                                } else {
                                    Text(if (regPhoneOtpSent) "Resend" else "Verify", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                        }
                    }
                    if (REQUIRE_PHONE_OTP && regPhoneOtpSent && !regPhoneVerified) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = regPhoneOtp,
                                onValueChange = { regPhoneOtp = it.filter { c -> c.isDigit() }.take(6) },
                                label = { Text("Enter 6-Digit SMS OTP") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                enabled = !isLoading && !isPhoneBusy && regPhoneOtp.length == 6,
                                onClick = {
                                    isPhoneBusy = true
                                    errorMsg = null
                                    FirebasePhoneAuthHelper.verifyCode(
                                        otpCode = regPhoneOtp,
                                        onSuccess = { idToken ->
                                            isPhoneBusy = false
                                            regPhoneVerified = true
                                            regPhoneIdToken = idToken
                                            regPhoneOtpSent = false
                                            infoMsg = "Mobile number verified!"
                                        },
                                        onError = { msg ->
                                            isPhoneBusy = false
                                            errorMsg = msg
                                        }
                                    )
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A)),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp)
                            ) {
                                Text("Confirm", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = regEmail,
                            onValueChange = {
                                regEmail = it
                                regEmailVerified = false
                                regOtpSent = false
                                regEmailOtp = ""
                                infoMsg = null
                            },
                            label = { Text("Business Email *") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        if (regEmailVerified) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0xFFDCFCE7))
                                    .padding(horizontal = 10.dp, vertical = 12.dp)
                            ) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF166534), modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Verified", color = Color(0xFF166534), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        } else {
                            Button(
                                enabled = !isLoading && regEmail.contains("@"),
                                onClick = {
                                    scope.launch {
                                        isLoading = true
                                        errorMsg = null
                                        infoMsg = null
                                        try {
                                            withContext(Dispatchers.IO) {
                                                PartnerApiClient.api.sendEmailOtp(
                                                    PartnerEmailSendOtpRequest(
                                                        email = regEmail.trim().lowercase(),
                                                        mode = "REGISTER",
                                                        pharmacyName = regPharmacyName.trim().ifBlank { null }
                                                    )
                                                )
                                            }
                                            regOtpSent = true
                                            infoMsg = "OTP sent to ${regEmail.trim().lowercase()}. Enter it below to verify."
                                        } catch (e: Exception) {
                                            errorMsg = extractPartnerError(e, "Failed to send email OTP.")
                                        } finally {
                                            isLoading = false
                                        }
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0F766E)),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp)
                            ) {
                                Text(if (regOtpSent) "Resend" else "Verify", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    if (regOtpSent && !regEmailVerified) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = regEmailOtp,
                                onValueChange = { regEmailOtp = it.filter { c -> c.isDigit() }.take(6) },
                                label = { Text("Enter 6-Digit Email OTP") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                enabled = !isLoading && regEmailOtp.length == 6,
                                onClick = {
                                    scope.launch {
                                        isLoading = true
                                        errorMsg = null
                                        infoMsg = null
                                        try {
                                            withContext(Dispatchers.IO) {
                                                PartnerApiClient.api.verifyEmailOtpRegister(
                                                    PartnerEmailVerifyOtpRequest(
                                                        email = regEmail.trim().lowercase(),
                                                        otp = regEmailOtp.trim(),
                                                        mode = "REGISTER"
                                                    )
                                                )
                                            }
                                            regEmailVerified = true
                                            infoMsg = "Business email verified!"
                                        } catch (e: Exception) {
                                            errorMsg = extractPartnerError(e, "Incorrect or expired OTP.")
                                        } finally {
                                            isLoading = false
                                        }
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A)),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp)
                            ) {
                                Text("Confirm", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    OutlinedTextField(value = regDl, onValueChange = { regDl = it }, label = { Text("Drug Licence No. (20B/21B) *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = regUpi, onValueChange = { regUpi = it }, label = { Text("Payout UPI ID (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = regPin, onValueChange = { regPin = it }, label = { Text("Create PIN / Password (min 4) *") }, visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), singleLine = true, modifier = Modifier.fillMaxWidth())

                    HorizontalDivider(color = Color(0xFFE2E8F0), modifier = Modifier.padding(vertical = 4.dp))

                    // Store Location Picker: Current GPS OR Address Search
                    Text("Store Location", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0F172A))

                    OutlinedButton(
                        onClick = {
                            locationPermissionLauncher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.ACCESS_COARSE_LOCATION
                                )
                            )
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (isLocating) {
                            CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Detecting GPS location…")
                        } else {
                            Icon(Icons.Default.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp), tint = Color(0xFF0F766E))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Use Current GPS Location", color = Color(0xFF0F766E), fontWeight = FontWeight.SemiBold)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = locationQuery,
                            onValueChange = { locationQuery = it },
                            label = { Text("Search Place / Sector / Pincode") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = {
                                scope.launch {
                                    isLocating = true
                                    locationSuggestions = PartnerLocationHelper.searchAddress(context, locationQuery)
                                    isLocating = false
                                    if (locationSuggestions.isEmpty()) {
                                        errorMsg = "No matching location found. Try a broader area or city name."
                                    } else {
                                        errorMsg = null
                                    }
                                }
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF0F766E))
                        ) {
                            Icon(Icons.Default.Search, contentDescription = "Search location", tint = Color.White)
                        }
                    }

                    if (locationSuggestions.isNotEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFFF8FAFC))
                                .border(1.dp, Color(0xFFCBD5E1), RoundedCornerShape(12.dp))
                        ) {
                            locationSuggestions.forEach { suggestion ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            regAddress = suggestion.addressLine
                                            regCity = suggestion.city
                                            regState = suggestion.state
                                            regPincode = suggestion.pincode
                                            regLat = suggestion.latitude
                                            regLng = suggestion.longitude
                                            locationQuery = ""
                                            locationSuggestions = emptyList()
                                            errorMsg = null
                                        }
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.LocationOn, contentDescription = null, tint = Color(0xFF0F766E), modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(suggestion.addressLine, fontSize = 12.sp, color = Color(0xFF1E293B))
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = regAddress,
                        onValueChange = { regAddress = it },
                        label = { Text("Selected Store Address *") },
                        modifier = Modifier.fillMaxWidth()
                    )

                    Text(
                        text = "Coordinates: ${String.format(Locale.US, "%.4f, %.4f", regLat, regLng)} • $regCity ($regPincode)",
                        fontSize = 11.sp,
                        color = Color(0xFF0F766E),
                        fontWeight = FontWeight.Medium
                    )

                    HorizontalDivider(color = Color(0xFFE2E8F0), modifier = Modifier.padding(vertical = 4.dp))

                    // Drug Licence Certificate Upload
                    Text("Drug Licence / Certificate (Image or PDF)", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0F172A))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (licenceUri != null) Color(0xFFF0FDFA) else Color(0xFFF8FAFC))
                            .border(
                                1.dp,
                                if (licenceUri != null) Color(0xFF0F766E) else Color(0xFFCBD5E1),
                                RoundedCornerShape(12.dp)
                            )
                            .clickable {
                                licencePicker.launch(arrayOf("image/*", "application/pdf"))
                            }
                            .padding(12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = if (licenceUri != null) Icons.Default.CheckCircle else Icons.Default.AttachFile,
                                contentDescription = null,
                                tint = Color(0xFF0F766E),
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = licenceFileName ?: "Tap to upload Form 20B / 21B certificate",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color(0xFF0F172A)
                                )
                                Text(
                                    text = if (licenceUri != null) "Attached — will upload automatically on registration" else "Supports JPG, PNG, PDF (max 8 MB)",
                                    fontSize = 10.sp,
                                    color = Color(0xFF64748B)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    val regPhoneDigits = regPhone.filter { it.isDigit() }.takeLast(10)
                    val isRegPhoneValid = regPhoneDigits.length == 10 && regPhoneDigits.first() in '6'..'9'
                    Button(
                        enabled = !isLoading &&
                            regPharmacyName.isNotBlank() &&
                            isRegPhoneValid &&
                            (!REQUIRE_PHONE_OTP || (regPhoneVerified && !regPhoneIdToken.isNullOrBlank())) &&
                            regEmailVerified &&
                            regDl.isNotBlank() &&
                            regAddress.isNotBlank() &&
                            regPin.length >= 4,
                        onClick = {
                            scope.launch {
                                isLoading = true
                                errorMsg = null
                                try {
                                    val res = withContext(Dispatchers.IO) {
                                        PartnerApiClient.api.register(
                                            PartnerRegisterRequest(
                                                pharmacyName = regPharmacyName.trim(),
                                                branch = regBranch.ifBlank { regCity }.trim(),
                                                ownerName = regOwnerName.ifBlank { regPharmacyName }.trim(),
                                                phone = "+91$regPhoneDigits",
                                                firebasePhoneIdToken = regPhoneIdToken,
                                                email = regEmail.trim().lowercase(),
                                                password = regPin.trim(),
                                                drugLicenceNumber = regDl.trim(),
                                                address = regAddress.trim(),
                                                city = regCity.trim(),
                                                state = regState.trim(),
                                                pincode = regPincode.trim(),
                                                upiVpa = regUpi.trim().ifBlank { null },
                                                latitude = regLat,
                                                longitude = regLng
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

                                    // Upload attached Drug Licence certificate right after session token is saved
                                    licenceUri?.let { uri ->
                                        withContext(Dispatchers.IO) {
                                            val part = PartnerFileUploader.uriToMultipartPart(context, uri)
                                            if (part != null) {
                                                PartnerApiClient.api.uploadLicence(part)
                                            }
                                        }
                                    }

                                    onAuthenticated()
                                } catch (e: Exception) {
                                    errorMsg = extractPartnerError(e, "Registration failed")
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

        if (!infoMsg.isNullOrBlank()) {
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFDCFCE7)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = infoMsg ?: "",
                    fontSize = 12.sp,
                    color = Color(0xFF166534),
                    modifier = Modifier.padding(12.dp)
                )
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

        Spacer(modifier = Modifier.height(16.dp))
    }
}
