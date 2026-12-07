package com.opendronediary.repository

import com.opendronediary.model.MaintenanceInspectionRecord
import com.opendronediary.database.MaintenanceInspectionRecords
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.transactions.transaction
import java.time.LocalDateTime

class MaintenanceInspectionRecordRepository {
    
    fun getAllByUserId(userId: Int): List<MaintenanceInspectionRecord> = transaction {
        MaintenanceInspectionRecords.select { MaintenanceInspectionRecords.userId eq userId }
            .map { 
                MaintenanceInspectionRecord(
                    id = it[MaintenanceInspectionRecords.id],
                    inspectionDate = it[MaintenanceInspectionRecords.inspectionDate],
                    location = it[MaintenanceInspectionRecords.location],
                    inspectorName = it[MaintenanceInspectionRecords.inspectorName],
                    contentAndReason = it[MaintenanceInspectionRecords.contentAndReason],
                    content = it[MaintenanceInspectionRecords.content],
                    reason = it[MaintenanceInspectionRecords.reason],
                    replacedParts = it[MaintenanceInspectionRecords.replacedParts],
                    notes = it[MaintenanceInspectionRecords.notes],
                    userId = it[MaintenanceInspectionRecords.userId],
                    aircraftId = it[MaintenanceInspectionRecords.aircraftId],
                    totalFlightTime = it[MaintenanceInspectionRecords.totalFlightTime],
                    createdAt = it[MaintenanceInspectionRecords.createdAt],
                    updatedAt = it[MaintenanceInspectionRecords.updatedAt]
                )
            }
    }

    /** 場所の候補提示用に、場所の値だけを重複なしで取得する（全カラムは読み込まない）。 */
    fun getDistinctLocationsByUserId(userId: Int): List<String> = transaction {
        MaintenanceInspectionRecords.slice(MaintenanceInspectionRecords.location)
            .select { MaintenanceInspectionRecords.userId eq userId }
            .withDistinct()
            .map { it[MaintenanceInspectionRecords.location] }
    }

    fun getByIdAndUserId(id: Int, userId: Int): MaintenanceInspectionRecord? = transaction {
        MaintenanceInspectionRecords.select { (MaintenanceInspectionRecords.id eq id) and (MaintenanceInspectionRecords.userId eq userId) }
            .map { 
                MaintenanceInspectionRecord(
                    id = it[MaintenanceInspectionRecords.id],
                    inspectionDate = it[MaintenanceInspectionRecords.inspectionDate],
                    location = it[MaintenanceInspectionRecords.location],
                    inspectorName = it[MaintenanceInspectionRecords.inspectorName],
                    contentAndReason = it[MaintenanceInspectionRecords.contentAndReason],
                    content = it[MaintenanceInspectionRecords.content],
                    reason = it[MaintenanceInspectionRecords.reason],
                    replacedParts = it[MaintenanceInspectionRecords.replacedParts],
                    notes = it[MaintenanceInspectionRecords.notes],
                    userId = it[MaintenanceInspectionRecords.userId],
                    aircraftId = it[MaintenanceInspectionRecords.aircraftId],
                    totalFlightTime = it[MaintenanceInspectionRecords.totalFlightTime],
                    createdAt = it[MaintenanceInspectionRecords.createdAt],
                    updatedAt = it[MaintenanceInspectionRecords.updatedAt]
                )
            }
            .singleOrNull()
    }

    fun add(maintenanceInspectionRecord: MaintenanceInspectionRecord): MaintenanceInspectionRecord = transaction {
        val now = LocalDateTime.now()
        val insertedId = MaintenanceInspectionRecords.insert {
            it[inspectionDate] = maintenanceInspectionRecord.inspectionDate
            it[location] = maintenanceInspectionRecord.location
            it[inspectorName] = maintenanceInspectionRecord.inspectorName
            it[contentAndReason] = maintenanceInspectionRecord.contentAndReason
            it[content] = maintenanceInspectionRecord.content
            it[reason] = maintenanceInspectionRecord.reason
            it[replacedParts] = maintenanceInspectionRecord.replacedParts
            it[notes] = maintenanceInspectionRecord.notes
            it[userId] = maintenanceInspectionRecord.userId
            it[aircraftId] = maintenanceInspectionRecord.aircraftId
            it[totalFlightTime] = maintenanceInspectionRecord.totalFlightTime
            it[createdAt] = now
            it[updatedAt] = now
        } get MaintenanceInspectionRecords.id
        maintenanceInspectionRecord.copy(id = insertedId, createdAt = now, updatedAt = now)
    }

    fun update(id: Int, maintenanceInspectionRecord: MaintenanceInspectionRecord, userId: Int): Boolean = transaction {
        val updateCount = MaintenanceInspectionRecords.update(
            { (MaintenanceInspectionRecords.id eq id) and (MaintenanceInspectionRecords.userId eq userId) }
        ) {
            it[inspectionDate] = maintenanceInspectionRecord.inspectionDate
            it[location] = maintenanceInspectionRecord.location
            it[inspectorName] = maintenanceInspectionRecord.inspectorName
            it[contentAndReason] = maintenanceInspectionRecord.contentAndReason
            it[content] = maintenanceInspectionRecord.content
            it[reason] = maintenanceInspectionRecord.reason
            it[replacedParts] = maintenanceInspectionRecord.replacedParts
            it[notes] = maintenanceInspectionRecord.notes
            it[aircraftId] = maintenanceInspectionRecord.aircraftId
            it[totalFlightTime] = maintenanceInspectionRecord.totalFlightTime
            it[updatedAt] = LocalDateTime.now()
        }
        updateCount > 0
    }

    fun delete(id: Int, userId: Int): Boolean = transaction {
        val deleteCount = MaintenanceInspectionRecords.deleteWhere { 
            (MaintenanceInspectionRecords.id eq id) and (MaintenanceInspectionRecords.userId eq userId) 
        }
        deleteCount > 0
    }
}