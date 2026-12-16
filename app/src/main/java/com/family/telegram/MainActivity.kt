package com.family.telegram

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.viewmodel.compose.viewModel
import com.family.telegram.data.local.ChatEntity
import com.family.telegram.ui.screens.*
import com.family.telegram.ui.theme.*
import com.family.telegram.viewmodel.MessengerViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val vm: MessengerViewModel = viewModel()
            val isLoggedIn by vm.isLoggedIn.collectAsState()
            val isDark by vm.isDarkTheme.collectAsState()
            var selectedChat by remember { mutableStateOf<ChatEntity?>(null) }

            val palette = if (isDark) TelegramNightBluePalette else TelegramDayPalette

            CompositionLocalProvider(
                LocalTelegramColors provides palette,
                LocalLayoutDirection provides LayoutDirection.Rtl
            ) {
                when {
                    !isLoggedIn -> AuthScreen(vm)
                    selectedChat != null -> {
                        BackHandler { selectedChat = null }
                        ChatScreen(
                            vm = vm,
                            chat = selectedChat!!,
                            onBack = { selectedChat = null }
                        )
                    }
                    else -> ChatListScreen(
                        vm = vm,
                        onOpenChat = { selectedChat = it }
                    )
                }
            }
        }
    }
}
