package com.opendronediary.service

import com.opendronediary.model.FlightLog
import com.opendronediary.repository.AircraftRepository
import com.opendronediary.repository.FlightLogRepository
import org.jetbrains.exposed.sql.transactions.transaction
import utils.FlightHours
import utils.WeatherCatalog
import utils.FlightTimeCalculator

class FlightLogService(
    private val repository: FlightLogRepository,
    private val aircraftRepository: AircraftRepository? = null
) {
    fun getAllByUserId(userId: Int): List<FlightLog> = repository.getAllByUserId(userId)
    fun getByIdAndUserId(id: Int, userId: Int): FlightLog? = repository.getByIdAndUserId(id, userId)
    
    fun add(flightLog: FlightLog): FlightLog {
        val enhancedFlightLog = enhanceFlightLogWithCalculations(flightLog)
        return repository.add(enhancedFlightLog)
    }
    
    fun update(id: Int, flightLog: FlightLog, userId: Int): Boolean {
        val enhancedFlightLog = enhanceFlightLogWithCalculations(flightLog)
        return repository.update(id, enhancedFlightLog, userId)
    }
    
    fun delete(id: Int, userId: Int): Boolean = repository.delete(id, userId)
    
    private fun enhanceFlightLogWithCalculations(input: FlightLog): FlightLog {
        // 天候・風況は全ての書き込み経路（フォーム・JSON API）で正規化する
        // 連続飛行でない記録では電源停止時間を保持しない（表示・計算の混乱を防ぐ）
        val flightLog = input.copy(
            weather = WeatherCatalog.normalize(input.weather),
            windDirection = WeatherCatalog.normalizeWindDirection(input.windDirection),
            windSpeed = WeatherCatalog.normalizeWindSpeed(input.windSpeed),
            temperature = WeatherCatalog.normalizeTemperature(input.temperature),
            powerOffMinutes = if (input.continuousFlight) input.powerOffMinutes?.coerceIn(0, 24 * 60) else null
        )
        // Calculate total flight time if takeoff and landing times are provided
        val calculatedFlightTime = if (!flightLog.takeoffTime.isNullOrEmpty() && !flightLog.landingTime.isNullOrEmpty()) {
            FlightTimeCalculator.calculateFlightDuration(flightLog.takeoffTime, flightLog.landingTime)
        } else null
        
        // 連続飛行では、時刻差から電源停止時間を差し引いた正味飛行時間を積算に使う
        val netFlightTime = if (flightLog.continuousFlight) {
            FlightTimeCalculator.netFlightDuration(flightLog.takeoffTime, flightLog.landingTime, flightLog.powerOffMinutes)
        } else null
        // Use calculated time if available and no manual total flight time was provided
        val finalTotalFlightTime = when {
            !flightLog.totalFlightTime.isNullOrEmpty() -> flightLog.totalFlightTime // Use manually entered value
            netFlightTime != null -> netFlightTime
            calculatedFlightTime != null -> calculatedFlightTime // Use calculated value
            else -> flightLog.totalFlightTime // Keep original (which may be null)
        }
        
        val withDuration = flightLog.copy(totalFlightTime = finalTotalFlightTime)
        val cumulative = cumulativeMinutes(withDuration)
        return if (cumulative == null) withDuration else withDuration.copy(cumulativeFlightMinutes = cumulative)
    }

    private fun cumulativeMinutes(flightLog: FlightLog): Int? {
        val aircraftId = flightLog.aircraftId ?: return null
        val aircraftRepo = aircraftRepository ?: return null
        return transaction {
            val aircraft = aircraftRepo.getByIdAndUserId(aircraftId, flightLog.userId) ?: return@transaction null
            val others = repository.getAllByUserId(flightLog.userId)
                .filter { it.aircraftId == aircraftId && it.id != flightLog.id }
            val thisMinutes = FlightHours.flightMinutes(flightLog)
            FlightHours.snapshotMinutes(
                aircraft.initialTotalMinutes,
                others,
                thisMinutes,
                flightLog.flightDate,
                flightLog.id
            )
        }
    }
}

