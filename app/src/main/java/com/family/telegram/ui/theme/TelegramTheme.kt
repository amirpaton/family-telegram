package com.family.telegram.ui.theme

import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

data class TelegramPalette(
    val topBar: Color,
    val topBarContent: Color,
    val background: Color,
    val chatBackground: Color,
    val bubbleOut: Color,
    val bubbleIn: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val timeOut: Color,
    val timeIn: Color,
    val accent: Color,
    val unreadBadge: Color,
    val tickColor: Color,
    val inputBg: Color,
    val divider: Color,
    val onlineText: Color
)

// تم کلاسیک روز تلگرام
val TelegramDayPalette = TelegramPalette(
    topBar = Color(0xFF517DA2),
    topBarContent = Color.White,
    background = Color(0xFFFFFFFF),
    chatBackground = Color(0xFFD6E2EA),
    bubbleOut = Color(0xFFEFFDDE),
    bubbleIn = Color(0xFFFFFFFF),
    textPrimary = Color(0xFF000000),
    textSecondary = Color(0xFF8D969D),
    timeOut = Color(0xFF62AC55),
    timeIn = Color(0xFFA0ACB6),
    accent = Color(0xFF54A9EB),
    unreadBadge = Color(0xFF4ECC5E),
    tickColor = Color(0xFF4FAE4E),
    inputBg = Color(0xFFFFFFFF),
    divider = Color(0xFFD9D9D9),
    onlineText = Color(0xFFD2EAFD)
)

// تم محبوب آبی شب تلگرام (Night Blue)
val TelegramNightBluePalette = TelegramPalette(
    topBar = Color(0xFF1F2D3B),
    topBarContent = Color(0xFFF5F5F5),
    background = Color(0xFF17212B),
    chatBackground = Color(0xFF0E1621),
    bubbleOut = Color(0xFF2B5278),
    bubbleIn = Color(0xFF182533),
    textPrimary = Color(0xFFF5F5F5),
    textSecondary = Color(0xFF7F91A4),
    timeOut = Color(0xFF8AB4DB),
    timeIn = Color(0xFF6C7F91),
    accent = Color(0xFF5288C1),
    unreadBadge = Color(0xFF5288C1),
    tickColor = Color(0xFF64B5F6),
    inputBg = Color(0xFF17212B),
    divider = Color(0xFF101921),
    onlineText = Color(0xFF64B5F6)
)

val LocalTelegramColors = staticCompositionLocalOf { TelegramNightBluePalette }

// گرادیان‌های دقیق آواتارهای تلگرام
val TelegramAvatarGradients = listOf(
    listOf(Color(0xFFFF885E), Color(0xFFFF516A)), // قرمز/نارنجی
    listOf(Color(0xFFFFCD6A), Color(0xFFFFA85C)), // نارنجی/طلایی
    listOf(Color(0xFF82B1FF), Color(0xFF665FFF)), // بنفش
    listOf(Color(0xFFA0DE7E), Color(0xFF54CB68)), // سبز
    listOf(Color(0xFF53EDD6), Color(0xFF28C9B7)), // فیروزه‌ای
    listOf(Color(0xFF72D5FD), Color(0xFF2A9EF1)), // آبی تلگرام
    listOf(Color(0xFFE0A2F3), Color(0xFFD669ED))  // صورتی
)

fun avatarBrush(colorIndex: Int): Brush {
    val pair = TelegramAvatarGradients[kotlin.math.abs(colorIndex) % TelegramAvatarGradients.size]
    return Brush.verticalGradient(pair)
}

fun senderNameColor(senderId: Int): Color {
    val colors = listOf(
        Color(0xFFE17076), Color(0xFF7BC862), Color(0xFFE5CA77),
        Color(0xFF65AADD), Color(0xFFA695E7), Color(0xFFEE7AAE), Color(0xFF6EC9CB)
    )
    return colors[kotlin.math.abs(senderId) % colors.size]
}
