package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "dz_scripts")
data class DzScriptEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val fileName: String,
    val description: String,
    val code: String,
    val isPinned: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "vault_history")
data class VaultHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val fileName: String,
    val format: String,
    val operation: String,
    val sizeBytes: Int,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "team_keys")
data class TeamKeyEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val keyCode: String,
    val label: String,
    val tier: String,
    val isActive: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "team_notices")
data class TeamNoticeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val body: String,
    val category: String,
    val isPinned: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
)
