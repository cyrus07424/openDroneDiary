package com.opendronediary.model

import java.time.LocalDateTime

data class MaintenanceInspectionRecord(
    val id: Int,
    val inspectionDate: String, // 点検整備の実施の年月日
    val location: String, // 場所
    val inspectorName: String, // 実施者の氏名
    val contentAndReason: String, // 点検・修理・改造・整備の内容・理由（一体化した表示用。新規保存時は content/reason から組み立てる）
    val userId: Int,
    val aircraftId: Int? = null,
    val totalFlightTime: String? = null, // 実施時点の製造後総飛行時間
    // 様式3の記載事項の内訳（旧データでは null のため contentAndReason 側を参照する）
    val content: String? = null, // 点検・修理・改造・整備の内容
    val reason: String? = null, // 実施の理由
    val replacedParts: String? = null, // 交換部品名（部品を交換した場合）
    val notes: String? = null, // その他特記事項
    val createdAt: LocalDateTime? = null,
    val updatedAt: LocalDateTime? = null
)