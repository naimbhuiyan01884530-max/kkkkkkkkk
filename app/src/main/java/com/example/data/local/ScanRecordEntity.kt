package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "scan_records",
    indices = [
        Index(value = ["rawValue"]),
        Index(value = ["createdAt"])
    ]
)
data class ScanRecordEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val rawValue: String,
    val displayTitle: String,
    val category: String,
    val format: Int,
    val formatName: String,
    val isPinned: Boolean = false,
    val isMyCard: Boolean = false,
    val isGenerated: Boolean = false,
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)
