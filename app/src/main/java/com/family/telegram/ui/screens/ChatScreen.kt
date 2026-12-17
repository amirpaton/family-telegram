package com.family.telegram.ui.screens
import androidx.compose.runtime.collectAsState

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import com.family.telegram.data.local.ChatEntity
import com.family.telegram.data.local.MessageEntity
import com.family.telegram.ui.theme.*
import com.family.telegram.viewmodel.MessengerViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    vm: MessengerViewModel,
    chat: ChatEntity,
    onBack: () -> Unit
) {
    val tg = LocalTelegramColors.current
    val messages = vm.observeMessages(chat.id).collectAsState(initial .collectAsState()= emptyList())
    val typingMap = vm.typingStatusByChat.collectAsState()
    val typingText = typingMap[chat.id]
    var inputText = remember { mutableStateOf("") }.collectAsState()

    DisposableEffect(chat.id) {
        vm.enterChat(chat.id)
        onDispose {
            vm.sendTyping(chat.id, false)
            vm.leaveChat()
        }
    }

    Scaffold(
        containerColor = tg.chatBackground,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = tg.topBar),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "بازگشت", tint = tg.topBarContent)
                    }
                },
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(avatarBrush(chat.avatarColor)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(chat.title.take(1), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        }
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(chat.title, color = tg.topBarContent, fontSize = 16.5.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                text = typingText ?: if (chat.isGroup) "گروه خانوادگی" else if (chat.isOnline) "آنلاین" else "آخرین بازدید به تازگی",
                                color = if (typingText != null || chat.isOnline) tg.onlineText else tg.textSecondary,
                                fontSize = 12.5.sp
                            )
                        }
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding() // بالا آمدن روان نوار تایپ همراه با کیبورد
        ) {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                reverseLayout = true,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(messages, key = { it.clientId }) { msg ->
                    TelegramMessageBubble(msg = msg, showSenderName = chat.isGroup && !msg.isMine)
                }
            }

            // نوار ورودی پایین دقیقاً مشابه تلگرام
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(tg.inputBg)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                IconButton(onClick = { /* ایموجی در فاز ۲ */ }) {
                    Icon(Icons.Default.SentimentSatisfied, contentDescription = null, tint = tg.textSecondary)
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (inputText.isEmpty()) {
                        Text("پیام...", color = tg.textSecondary, fontSize = 16.sp)
                    }
                    BasicTextField(
                        value = inputText,
                        onValueChange = {
                            inputText = it
                            vm.sendTyping(chat.id, it.isNotBlank())
                        },
                        textStyle = TextStyle(color = tg.textPrimary, fontSize = 16.sp),
                        cursorBrush = SolidColor(tg.accent),
                        maxLines = 5,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                AnimatedVisibility(visible = inputText.isNotBlank()) {
                    IconButton(
                        onClick = {
                            vm.sendMessage(chat.id, inputText)
                            inputText = ""
                            vm.sendTyping(chat.id, false)
                        }
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.Send,
                            contentDescription = "ارسال",
                            tint = tg.accent,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
                if (inputText.isBlank()) {
                    IconButton(onClick = { /* ویس در فاز ۳ */ }) {
                        Icon(Icons.Default.Mic, contentDescription = null, tint = tg.textSecondary)
                    }
                }
            }
        }
    }
}

@Composable
private fun TelegramMessageBubble(msg: MessageEntity, showSenderName: Boolean) {
    val tg = LocalTelegramColors.current
    val bubbleShape = RoundedCornerShape(
        topStart = 16.dp,
        topEnd = 16.dp,
        bottomStart = if (msg.isMine) 16.dp else 4.dp,
        bottomEnd = if (msg.isMine) 4.dp else 16.dp
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (msg.isMine) Arrangement.End else Arrangement.Start
    ) {
        Column(
            modifier = Modifier
                .widthIn(min = 84.dp, max = 300.dp)
                .shadow(0.5.dp, bubbleShape)
                .clip(bubbleShape)
                .background(if (msg.isMine) tg.bubbleOut else tg.bubbleIn)
                .padding(horizontal = 11.dp, vertical = 7.dp)
        ) {
            if (showSenderName) {
                Text(
                    text = msg.senderName,
                    color = senderNameColor(msg.senderId),
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.5.sp
                )
                Spacer(Modifier.height(2.dp))
            }

            Text(
                text = msg.text,
                color = tg.textPrimary,
                fontSize = 15.5.sp,
                lineHeight = 21.sp
            )

            Spacer(Modifier.height(2.dp))

            Row(
                modifier = Modifier.align(Alignment.End),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = formatTime(msg.timestamp),
                    color = if (msg.isMine) tg.timeOut else tg.timeIn,
                    fontSize = 11.sp
                )
                if (msg.isMine) {
                    Spacer(Modifier.width(4.dp))
                    StatusTickIcon(status = msg.status, tint = tg.tickColor)
                }
            }
        }
    }
}
