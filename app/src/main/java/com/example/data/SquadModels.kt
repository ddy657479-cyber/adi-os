package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

const val SQUAD_MAX_SLOTS = 4
const val SQUAD_GROUP_MAX_MEMBERS = 4

fun squadSlotId(index: Int): String = "slot_${index.coerceIn(0, SQUAD_MAX_SLOTS - 1)}"

val DefaultSquadEmojis: List<String> = listOf(
    "🎮", "🔥", "⚡", "👑", "🛡️", "🎯", "🚀", "💎", "🐺", "🦅", "⚔️", "🎧"
)

@Keep
@IgnoreExtraProperties
data class SquadMember(
    @DocumentId val id: String = "",
    val userId: String = "",
    val slotIndex: Int = 0,
    val memberUid: String = "",
    val name: String = "",
    val photoUrl: String = "",
    val avatarEmoji: String = "🎮",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)
