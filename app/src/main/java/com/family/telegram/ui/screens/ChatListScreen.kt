package com.family.telegram.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.family.telegram.data.local.ChatEntity
import com.family.telegram.ui.theme.LocalTelegramColors
import com.family.telegram.ui.theme.avatarBrush
import com.family.telegram.viewmodel.MessengerViewModel
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatListScreen(vm: MessengerViewModel, onOpenChat: (ChatEntity) -> Unit) {
    val tg = LocalTelegramColors.current
    val chats by vm.chats.collectAsState()
    val users by vm.familyUsers.collectAsState()
    val isDark by vm.isDarkTheme.collectAsState()
    var showContactsSheet by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = tg.background,
        topBar = {
            TopAppBar(
                title = { Text("پیام‌رسان خانواده", color = tg.topBarContent, fontWeight = FontWeight.SemiBold, fontSize = 19.sp) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = tg.topBar),
                navigationIcon = {
                    IconButton(onClick = { vm.refreshChats() }) {
                        Icon(Icons.Default.Menu, contentDescription = null, tint = tg.topBarContent)
                    }
                },
                actions = {
                    IconButton(onClick = { vm.toggleTheme() }) {
                        Icon(
                            if (isDark) Icons.Default.LightMode else Icons.Default.DarkMode,
                            contentDescription = "تغییر تم",
                            tint = tg.topBarContent
                        )
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    vm.refreshUsers()
                    showContactsSheet = true
                },
                shape = CircleShape,
                containerColor = tg.accent,
                contentColor = Color.White,
                modifier = Modifier.size(56.dp)
            ) {
                Icon(Icons.Default.Edit, contentDescription = "گفتگوی جدید")
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            items(chats, key = { it.id }) { chat ->
                TelegramChatRow(chat = chat, onClick = { onOpenChat(chat) })
                HorizontalDivider(
                    modifier = Modifier.padding(start = 78.dp),
                    thickness = 0.6.dp,
                    color = tg.divider
                )
            }
        }
    }

    // لیست مخاطبین خانواده (برای شروع چت خصوصی)
    if (showContactsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showContactsSheet = false },
            containerColor = tg.background
        ) {
            Text(
                "اعضای خانواده",
                color = tg.textPrimary, fontWeight = FontWeight.Bold, fontSize = 17.sp,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
            )
            LazyColumn(modifier = Modifier.padding(bottom = 24.dp)) {
                items(users) { user ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                showContactsSheet = false
                                vm.openDirectChat(user.id) { chatId ->
                                    chats.find { it.id == chatId }?.let(onOpenChat) ?: onOpenChat(
                                        ChatEntity(chatId, user.display_name, false, user.avatar_color, user.online, "", System.currentTimeMillis(), false, 1, 0)
                                    )
                                }
                            }
                            .padding(horizontal = 20.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier.size(44.dp).clip(CircleShape).background(avatarBrush(user.avatar_color)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(user.display_name.take(1), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        }
                        Spacer(Modifier.width(14.dp))
                        Column {
                            Text(user.display_name, color = tg.textPrimary, fontWeight = FontWeight.Medium, fontSize = 16.sp)
                            Text(
                                if (user.online) "آنلاین" else "آخرین بازدید به تازگی",
                                color = if (user.online) tg.accent else tg.textSecondary,
                                fontSize = 13.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TelegramChatRow(chat: ChatEntity, onClick: () -> Unit) {
    val tg = LocalTelegramColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // آواتار دایره‌ای گرادیانی تلگرام + نقطه سبز آنلاین
        Box {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(CircleShape)
                    .background(avatarBrush(chat.avatarColor)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = chat.title.take(1).uppercase(),
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 21.sp
                )
            }
            if (chat.isOnline && !chat.isGroup) {
                Box(
                    modifier = Modifier
                        .size(14.dp)
                        .align(Alignment.BottomEnd)
                        .clip(CircleShape)
                        .background(tg.background)
                        .padding(2.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF4ECC5E))
                )
            }
        }

        Spacer(Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (chat.isGroup) {
                    Icon(Icons.Default.Group, contentDescription = null, tint = tg.textSecondary, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                }
                Text(
                    text = chat.title,
                    color = tg.textPrimary,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 16.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (chat.lastSenderIsMe) {
                    StatusTickIcon(status = chat.lastMessageStatus, tint = tg.tickColor)
                    Spacer(Modifier.width(4.dp))
                }
                Text(
                    text = formatTime(chat.lastTimestamp),
                    color = tg.textSecondary,
                    fontSize = 12.sp
                )
            }
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = chat.lastMessage,
                    color = tg.textSecondary,
                    fontSize = 14.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (chat.unreadCount > 0) {
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .defaultMinSize(minWidth = 22.dp, minHeight = 22.dp)
                            .clip(CircleShape)
                            .background(tg.unreadBadge)
                            .padding(horizontal = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = chat.unreadCount.toString(),
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun StatusTickIcon(status: Int, tint: Color) {
    val icon = when (status) {
        0 -> Icons.Default.Schedule
        1 -> Icons.Default.Done
        else -> Icons.Default.DoneAll
    }
    Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
}

fun formatTime(millis: Long): String {
    val sdf = SimpleDateFormat("HH:mm", Locale.getDefault())
    return sdf.format(Date(millis))
}
