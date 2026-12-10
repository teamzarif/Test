package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface DzDao {
    @Query("SELECT * FROM dz_scripts ORDER BY isPinned DESC, updatedAt DESC")
    fun observeScripts(): Flow<List<DzScriptEntity>>

    @Query("SELECT COUNT(*) FROM dz_scripts")
    suspend fun countScripts(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertScript(script: DzScriptEntity): Long

    @Query("DELETE FROM dz_scripts WHERE id = :id")
    suspend fun deleteScript(id: Long)

    @Query("SELECT * FROM vault_history ORDER BY timestamp DESC LIMIT 40")
    fun observeVaultHistory(): Flow<List<VaultHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertVaultHistory(entry: VaultHistoryEntity)

    @Query("DELETE FROM vault_history")
    suspend fun clearVaultHistory()

    @Query("SELECT * FROM team_keys ORDER BY createdAt DESC")
    fun observeTeamKeys(): Flow<List<TeamKeyEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTeamKey(key: TeamKeyEntity)

    @Query("UPDATE team_keys SET isActive = :active WHERE id = :id")
    suspend fun setTeamKeyActive(id: Long, active: Boolean)

    @Query("DELETE FROM team_keys WHERE id = :id")
    suspend fun deleteTeamKey(id: Long)

    @Query("SELECT * FROM team_notices ORDER BY isPinned DESC, createdAt DESC")
    fun observeTeamNotices(): Flow<List<TeamNoticeEntity>>

    @Query("SELECT COUNT(*) FROM team_notices")
    suspend fun countNotices(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTeamNotice(notice: TeamNoticeEntity)

    @Query("DELETE FROM team_notices WHERE id = :id")
    suspend fun deleteTeamNotice(id: Long)
}
