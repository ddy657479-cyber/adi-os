package com.example.core

data class ConnectSticker(
    val id: String,
    val emoji: String,
    val labelAr: String,
    val accentHex: Long
)

object ConnectStickers {
    val all: List<ConnectSticker> = listOf(
        ConnectSticker("adi_crown", "👑", "أسطورة ADI", 0xFF10B981),
        ConnectSticker("adi_fire", "🔥", "نار!", 0xFF8B5CF6),
        ConnectSticker("adi_respect", "🫡", "احترام", 0xFF10B981),
        ConnectSticker("adi_gg", "🎮", "يلا لعبة", 0xFF8B5CF6),
        ConnectSticker("adi_rocket", "🚀", "انطلاق", 0xFF14B8A6),
        ConnectSticker("adi_love", "💚", "شكراً", 0xFF10B981),
        ConnectSticker("adi_dark", "😈", "جاهز", 0xFF8B5CF6),
        ConnectSticker("adi_100", "💯", "ممتاز", 0xFF10B981)
    )

    fun byId(id: String): ConnectSticker? = all.firstOrNull { it.id == id }
}
