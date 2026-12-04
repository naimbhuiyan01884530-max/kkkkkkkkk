package com.example.data.repository

import com.example.data.local.ScanRecordDao
import com.example.data.local.ScanRecordEntity
import com.example.domain.parser.OfflineBarcodeParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

class VaultRepository(
    private val dao: ScanRecordDao
) {
    val allRecords: Flow<List<ScanRecordEntity>> = dao.observeAll()
    val myCards: Flow<List<ScanRecordEntity>> = dao.observeMyCards()

    suspend fun saveScan(
        rawValue: String,
        format: Int,
        ignoreDuplicates: Boolean,
        isGenerated: Boolean = false
    ): ScanRecordEntity = withContext(Dispatchers.IO) {
        val trimmed = rawValue.trim()
        val now = System.currentTimeMillis()
        val parsed = OfflineBarcodeParser.parse(trimmed, format)
        val formatName = OfflineBarcodeParser.formatDisplayName(format)

        if (ignoreDuplicates) {
            val existing = dao.findByRawValue(trimmed)
            if (existing != null) {
                val updated = existing.copy(
                    displayTitle = parsed.title,
                    category = parsed.category.name,
                    format = format,
                    formatName = formatName,
                    updatedAt = now
                )
                dao.update(updated)
                return@withContext updated
            }
        }

        val entity = ScanRecordEntity(
            rawValue = trimmed,
            displayTitle = parsed.title,
            category = parsed.category.name,
            format = format,
            formatName = formatName,
            isGenerated = isGenerated,
            createdAt = now,
            updatedAt = now
        )
        val newId = dao.insert(entity)
        entity.copy(id = newId)
    }

    suspend fun setPinned(id: Long, pinned: Boolean) = withContext(Dispatchers.IO) {
        dao.setPinned(id, pinned)
    }

    suspend fun setMyCard(id: Long, isCard: Boolean) = withContext(Dispatchers.IO) {
        dao.setMyCard(id, isCard)
    }

    suspend fun updateNote(id: Long, note: String) = withContext(Dispatchers.IO) {
        dao.updateNote(id, note.trim())
    }

    suspend fun deleteById(id: Long) = withContext(Dispatchers.IO) {
        dao.deleteById(id)
    }

    suspend fun clearUnpinned() = withContext(Dispatchers.IO) {
        dao.clearUnpinned()
    }

    suspend fun getById(id: Long): ScanRecordEntity? = withContext(Dispatchers.IO) {
        dao.getById(id)
    }

    suspend fun exportBackupJson(): String = withContext(Dispatchers.IO) {
        val records = dao.getAllOnce()
        val itemsArray = JSONArray()
        records.forEach { rec ->
            val obj = JSONObject().apply {
                put("rawValue", rec.rawValue)
                put("displayTitle", rec.displayTitle)
                put("category", rec.category)
                put("format", rec.format)
                put("formatName", rec.formatName)
                put("isPinned", rec.isPinned)
                put("isMyCard", rec.isMyCard)
                put("isGenerated", rec.isGenerated)
                put("note", rec.note)
                put("createdAt", rec.createdAt)
                put("updatedAt", rec.updatedAt)
            }
            itemsArray.put(obj)
        }
        JSONObject().apply {
            put("app", "Naim QR")
            put("schemaVersion", 1)
            put("exportedAt", System.currentTimeMillis())
            put("records", itemsArray)
        }.toString(2)
    }

    suspend fun importBackupJson(jsonText: String): Int = withContext(Dispatchers.IO) {
        val root = JSONObject(jsonText)
        val array = root.optJSONArray("records") ?: return@withContext 0
        var importedCount = 0

        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val rawValue = obj.optString("rawValue", "").trim()
            if (rawValue.isEmpty()) continue

            val format = obj.optInt("format", 256)
            val parsed = OfflineBarcodeParser.parse(rawValue, format)
            val displayTitle = obj.optString("displayTitle", "").ifBlank { parsed.title }
            val category = obj.optString("category", "").ifBlank { parsed.category.name }
            val formatName = obj.optString("formatName", "").ifBlank {
                OfflineBarcodeParser.formatDisplayName(format)
            }
            val isPinned = obj.optBoolean("isPinned", false)
            val isMyCard = obj.optBoolean("isMyCard", false)
            val isGenerated = obj.optBoolean("isGenerated", false)
            val note = obj.optString("note", "")
            val createdAt = obj.optLong("createdAt", System.currentTimeMillis())
            val updatedAt = obj.optLong("updatedAt", createdAt)

            val existing = dao.findByRawValue(rawValue)
            if (existing != null) {
                dao.update(
                    existing.copy(
                        isPinned = existing.isPinned || isPinned,
                        isMyCard = existing.isMyCard || isMyCard,
                        note = existing.note.ifBlank { note },
                        updatedAt = maxOf(existing.updatedAt, updatedAt)
                    )
                )
            } else {
                dao.insert(
                    ScanRecordEntity(
                        rawValue = rawValue,
                        displayTitle = displayTitle,
                        category = category,
                        format = format,
                        formatName = formatName,
                        isPinned = isPinned,
                        isMyCard = isMyCard,
                        isGenerated = isGenerated,
                        note = note,
                        createdAt = createdAt,
                        updatedAt = updatedAt
                    )
                )
            }
            importedCount++
        }
        importedCount
    }
}
