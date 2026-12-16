package com.family.telegram.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.family.telegram.ui.theme.LocalTelegramColors
import com.family.telegram.viewmodel.MessengerViewModel

@Composable
fun AuthScreen(vm: MessengerViewModel) {
    val tg = LocalTelegramColors.current
    var isRegister by remember { mutableStateOf(true) }
    var inviteCode by remember { mutableStateOf("FAMILY-2026") }
    var username by remember { mutableStateOf("") }
    var displayName by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    val error by vm.authError.collectAsState()
    val loading by vm.isAuthLoading.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(tg.background)
            .padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(84.dp)
                .clip(CircleShape)
                .background(tg.accent),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, tint = Color.White, modifier = Modifier.size(40.dp))
        }
        Spacer(Modifier.height(20.dp))
        Text(
            text = if (isRegister) "عضویت در پیام‌رسان خانواده" else "ورود به حساب",
            color = tg.textPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(24.dp))

        if (isRegister) {
            TgTextField(inviteCode, { inviteCode = it }, "کد دعوت خانوادگی")
            Spacer(Modifier.height(10.dp))
            TgTextField(displayName, { displayName = it }, "نام نمایشی (مثلاً: امیر)")
            Spacer(Modifier.height(10.dp))
        }
        TgTextField(username, { username = it }, "نام کاربری (انگلیسی)")
        Spacer(Modifier.height(10.dp))
        TgTextField(password, { password = it }, "رمز عبور", isPassword = true)

        error?.let {
            Spacer(Modifier.height(10.dp))
            Text(it, color = Color(0xFFFF6B6B), fontSize = 13.sp)
        }

        Spacer(Modifier.height(20.dp))
        Button(
            onClick = {
                if (isRegister) vm.register(inviteCode, username, displayName, password)
                else vm.login(username, password)
            },
            enabled = !loading,
            colors = ButtonDefaults.buttonColors(containerColor = tg.accent),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth().height(50.dp)
        ) {
            Text(if (loading) "لطفاً صبر کنید..." else if (isRegister) "ثبت‌نام و ورود" else "ورود", color = Color.White, fontSize = 16.sp)
        }

        Spacer(Modifier.height(12.dp))
        TextButton(onClick = { isRegister = !isRegister }) {
            Text(
                if (isRegister) "قبلاً عضو شده‌اید؟ ورود به حساب" else "حساب ندارید؟ ثبت‌نام با کد دعوت",
                color = tg.accent
            )
        }
    }
}

@Composable
private fun TgTextField(value: String, onChange: (String) -> Unit, label: String, isPassword: Boolean = false) {
    val tg = LocalTelegramColors.current
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label, color = tg.textSecondary) },
        singleLine = true,
        visualTransformation = if (isPassword) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = tg.textPrimary,
            unfocusedTextColor = tg.textPrimary,
            focusedBorderColor = tg.accent,
            unfocusedBorderColor = tg.divider
        ),
        modifier = Modifier.fillMaxWidth()
    )
}
