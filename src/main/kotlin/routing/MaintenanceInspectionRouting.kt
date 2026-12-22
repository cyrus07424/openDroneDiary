package routing

import io.ktor.server.response.*
import io.ktor.server.routing.*
import io.ktor.server.request.*
import io.ktor.server.sessions.*
import io.ktor.http.*
import com.opendronediary.model.MaintenanceInspectionRecord
import com.opendronediary.model.UserSession
import com.opendronediary.service.MaintenanceInspectionRecordService
import com.opendronediary.service.SlackService
import io.ktor.server.html.respondHtml
import kotlinx.html.*
import utils.GTMHelper.addGTMBodyScript
import utils.RequestContextHelper
import routing.bootstrapHead
import routing.addFormSubmissionModal

fun Route.configureMaintenanceInspectionRouting(
    maintenanceInspectionRecordService: MaintenanceInspectionRecordService,
    slackService: SlackService,
    aircraftService: com.opendronediary.service.AircraftService,
    flightLogService: com.opendronediary.service.FlightLogService,
    pilotService: com.opendronediary.service.PilotService
) {
    // Maintenance Inspection Record UI routes
    route("/maintenanceinspections/ui") {
        get {
            val session = call.sessions.get<UserSession>()
            if (session == null) {
                call.respondRedirect("/login")
                return@get
            }
            val maintenanceInspectionRecords = maintenanceInspectionRecordService.getAllByUserId(session.userId)
            val aircraft = aircraftService.getAllByUserId(session.userId)
            val pilots = pilotService.getAllByUserId(session.userId)
            // ダッシュボード等から機体を指定して遷移した場合は、作成フォームでその機体を初期選択する（自分の機体のみ）
            val preselectedAircraftId = call.request.queryParameters["aircraftId"]?.toIntOrNull()
                ?.takeIf { id -> aircraft.any { it.id == id } }
            val aircraftById = aircraft.associateBy { it.id }
            call.respondHtml {
                lang = "ja"
                head { bootstrapHead("点検整備記録一覧") }
                body {
                    addGTMBodyScript()
                    div(classes = "container mt-5") {
                        successAlert(call.request.queryParameters["success"])
                        div(classes = "row") {
                            div(classes = "col-12") {
                                div(classes = "card") {
                                    div(classes = "card-header d-flex justify-content-between align-items-center") {
                                        h1(classes = "card-title mb-0") { +"点検整備記録一覧" }
                                        div {
                                            a(href = "/maintenanceinspections/export.csv", classes = "btn btn-outline-success btn-sm me-2") { +"CSV" }
                                            a(href = "/", classes = "btn btn-outline-primary btn-sm") { +"トップへ" }
                                        }
                                    }
                                    div(classes = "card-body") {
                                        if (maintenanceInspectionRecords.isEmpty()) {
                                            div(classes = "alert alert-info") { +"まだ点検整備記録がありません。下のフォームから新規作成してください。" }
                                        } else {
                                            div(classes = "table-responsive") {
                                                table(classes = "table table-striped table-hover") {
                                                    thead(classes = "table-dark") {
                                                        tr {
                                                            th { +"ID" }
                                                            th { +"点検日" }
                                                            th { +"場所" }
                                                            th { +"実施者" }
                                                            th { +"機体" }
                                                            th { +"総飛行時間" }
                                                            th { +"内容・理由" }
                                                            th(classes = "text-center") { +"操作" }
                                                        }
                                                    }
                                                    tbody {
                                                        maintenanceInspectionRecords.forEach { record ->
                                                            tr {
                                                                td { +"${record.id}" }
                                                                td { +record.inspectionDate }
                                                                td { +record.location }
                                                                td { +record.inspectorName }
                                                                td { +(record.aircraftId?.let { aircraftById[it]?.registrationSymbol } ?: "—") }
                                                                td { +(record.totalFlightTime ?: "—") }
                                                                td { +record.contentAndReason }
                                                                td(classes = "text-center") {
                                                                    a(href = "/maintenanceinspections/ui/${record.id}", classes = "btn btn-sm btn-outline-primary me-2") { +"編集" }
                                                                    form(action = "/maintenanceinspections/ui/${record.id}/copy", method = FormMethod.post, classes = "d-inline me-2") {
                                                                        submitInput(classes = "btn btn-sm btn-outline-secondary") { value = "複製" }
                                                                    }
                                                                    form(action = "/maintenanceinspections/ui/${record.id}", method = FormMethod.post, classes = "d-inline") {
                                                                        hiddenInput { name = "_method"; value = "delete" }
                                                                        submitInput(classes = "btn btn-sm btn-outline-danger") { 
                                                                            value = "削除"
                                                                            attributes["onclick"] = "return confirm('本当に削除しますか？')"
                                                                        }
                                                                    }
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                                div(classes = "card mt-4") {
                                    div(classes = "card-header") {
                                        h2(classes = "card-title mb-0") { +"新規点検整備記録作成" }
                                    }
                                    div(classes = "card-body") {
                                        form(action = "/maintenanceinspections", method = FormMethod.post) {
                                            div(classes = "row") {
                                                div(classes = "col-md-6 mb-3") {
                                                    label(classes = "form-label") { +"点検年月日"; requiredBadge() }
                                                    textInput(classes = "form-control") { 
                                                        name = "inspectionDate"
                                                        type = InputType.date
                                                        required = true
                                                    }
                                                }
                                                div(classes = "col-md-6 mb-3") {
                                                    label(classes = "form-label") { +"場所"; requiredBadge() }
                                                    inspectionLocationInput(
                                                        locationSuggestions(maintenanceInspectionRecords.map { it.location }),
                                                        null,
                                                        "maintenance-location-history"
                                                    )
                                                }
                                            }
                                            div(classes = "row") {
                                                div(classes = "col-md-6 mb-3") {
                                                    label(classes = "form-label") { +"実施者の氏名"; requiredBadge() }
                                                    inspectorNameInput(pilots, null, "maintenance-inspector-pilots")
                                                }
                                                div(classes = "col-md-6 mb-3") {
                                                    label(classes = "form-label") { +"点検・修理・改造・整備の内容"; requiredBadge() }
                                                    textArea(classes = "form-control") {
                                                        name = "content"
                                                        placeholder = "内容を入力してください"
                                                        attributes["rows"] = "3"
                                                        required = true
                                                    }
                                                }
                                            }
                                            div(classes = "row") {
                                                div(classes = "col-md-6 mb-3") {
                                                    label(classes = "form-label") { +"実施の理由" }
                                                    textArea(classes = "form-control") {
                                                        name = "reason"
                                                        placeholder = "理由を入力してください"
                                                        attributes["rows"] = "2"
                                                    }
                                                }
                                                div(classes = "col-md-6 mb-3") {
                                                    label(classes = "form-label") { +"交換部品名（部品を交換した場合）" }
                                                    textInput(classes = "form-control") {
                                                        name = "replacedParts"
                                                        placeholder = "例: プロペラ、モーター"
                                                    }
                                                }
                                            }
                                            div(classes = "mb-3") {
                                                label(classes = "form-label") { +"その他特記事項" }
                                                textArea(classes = "form-control") {
                                                    name = "notes"
                                                    attributes["rows"] = "2"
                                                }
                                            }
                                            aircraftSelectField(aircraft, preselectedAircraftId)
                                            div(classes = "mb-3") {
                                                label(classes = "form-label") { +"実施時点の製造後総飛行時間" }
                                                textInput(classes = "form-control") {
                                                    name = "totalFlightTime"
                                                    placeholder = "空欄なら、選んだ機体の現在の総飛行時間を入れます"
                                                }
                                            }
                                            div(classes = "d-grid") {
                                                submitInput(classes = "btn btn-success") { value = "点検整備記録を追加" }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    addFormSubmissionModal()
                }
            }
        }
        get("/{id}") {
            val session = call.sessions.get<UserSession>()
            if (session == null) {
                call.respondRedirect("/login")
                return@get
            }
            val id = call.parameters["id"]?.toIntOrNull()
            val record = id?.let { maintenanceInspectionRecordService.getByIdAndUserId(it, session.userId) }
            val aircraft = aircraftService.getAllByUserId(session.userId)
            val pilots = pilotService.getAllByUserId(session.userId)
            val locationHistory = locationSuggestions(
                maintenanceInspectionRecordService.getDistinctLocationsByUserId(session.userId)
            )
            if (record == null) {
                call.respond(HttpStatusCode.NotFound)
                return@get
            }
            call.respondHtml {
                lang = "ja"
                head { bootstrapHead("点検整備記録編集") }
                body {
                    addGTMBodyScript()
                    div(classes = "container mt-5") {
                        div(classes = "row justify-content-center") {
                            div(classes = "col-md-8") {
                                div(classes = "card") {
                                    div(classes = "card-header d-flex justify-content-between align-items-center") {
                                        h1(classes = "card-title mb-0") { +"点検整備記録編集" }
                                        a(href = "/maintenanceinspections/ui", classes = "btn btn-outline-light btn-sm me-2") { +"一覧へ戻る" }
                                    }
                                    div(classes = "card-body") {
                                        form(action = "/maintenanceinspections/ui/${record.id}", method = FormMethod.post) {
                                            hiddenInput { name = "_method"; value = "put" }
                                            div(classes = "row") {
                                                div(classes = "col-md-6 mb-3") {
                                                    label(classes = "form-label") { +"点検年月日"; requiredBadge() }
                                                    textInput(classes = "form-control") { 
                                                        name = "inspectionDate"
                                                        type = InputType.date
                                                        value = record.inspectionDate
                                                        required = true
                                                    }
                                                }
                                                div(classes = "col-md-6 mb-3") {
                                                    label(classes = "form-label") { +"場所"; requiredBadge() }
                                                    inspectionLocationInput(locationHistory, record.location, "maintenance-location-history-edit")
                                                }
                                            }
                                            div(classes = "row") {
                                                div(classes = "col-md-6 mb-3") {
                                                    label(classes = "form-label") { +"実施者の氏名"; requiredBadge() }
                                                    inspectorNameInput(pilots, record.inspectorName, "maintenance-inspector-pilots-edit")
                                                }
                                                div(classes = "col-md-6 mb-3") {
                                                    label(classes = "form-label") { +"点検・修理・改造・整備の内容"; requiredBadge() }
                                                    textArea(classes = "form-control") {
                                                        name = "content"
                                                        attributes["rows"] = "3"
                                                        required = true
                                                        +(record.content ?: record.contentAndReason)
                                                    }
                                                }
                                            }
                                            div(classes = "row") {
                                                div(classes = "col-md-6 mb-3") {
                                                    label(classes = "form-label") { +"実施の理由" }
                                                    textArea(classes = "form-control") {
                                                        name = "reason"
                                                        attributes["rows"] = "2"
                                                        +(record.reason ?: "")
                                                    }
                                                }
                                                div(classes = "col-md-6 mb-3") {
                                                    label(classes = "form-label") { +"交換部品名（部品を交換した場合）" }
                                                    textInput(classes = "form-control") {
                                                        name = "replacedParts"
                                                        value = record.replacedParts ?: ""
                                                        placeholder = "例: プロペラ、モーター"
                                                    }
                                                }
                                            }
                                            div(classes = "mb-3") {
                                                label(classes = "form-label") { +"その他特記事項" }
                                                textArea(classes = "form-control") {
                                                    name = "notes"
                                                    attributes["rows"] = "2"
                                                    +(record.notes ?: "")
                                                }
                                            }
                                            aircraftSelectField(aircraft, record.aircraftId)
                                            div(classes = "mb-3") {
                                                label(classes = "form-label") { +"実施時点の製造後総飛行時間" }
                                                textInput(classes = "form-control") {
                                                    name = "totalFlightTime"
                                                    value = record.totalFlightTime ?: ""
                                                }
                                            }
                                            div(classes = "d-grid gap-2 d-md-block") {
                                                submitInput(classes = "btn btn-primary") { value = "更新" }
                                            }
                                        }
                                        hr()
                                        form(action = "/maintenanceinspections/ui/${record.id}", method = FormMethod.post) {
                                            hiddenInput { name = "_method"; value = "delete" }
                                            div(classes = "d-grid") {
                                                submitInput(classes = "btn btn-danger") { 
                                                    value = "削除"
                                                    attributes["onclick"] = "return confirm('本当に削除しますか？')"
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    addFormSubmissionModal()
                }
            }
        }
        post("/{id}/copy") {
            val session = call.sessions.get<UserSession>()
            if (session == null) {
                call.respondRedirect("/login")
                return@post
            }
            val id = call.parameters["id"]?.toIntOrNull()
            val source = id?.let { maintenanceInspectionRecordService.getByIdAndUserId(it, session.userId) }
            if (source == null) {
                call.respond(HttpStatusCode.NotFound)
                return@post
            }
            // 点検日は複製先の実施日として当日を初期値にし、編集画面で確認・修正してもらう。
            // 実施時点の総飛行時間は元の記録時点の値なので引き継がない
            val copied = maintenanceInspectionRecordService.add(
                source.copy(
                    id = 0,
                    inspectionDate = java.time.LocalDate.now().toString(),
                    totalFlightTime = null,
                    createdAt = null,
                    updatedAt = null
                )
            )
            call.respondRedirect("/maintenanceinspections/ui/${copied.id}")
        }
        post("/{id}") {
            val session = call.sessions.get<UserSession>()
            if (session == null) {
                call.respondRedirect("/login")
                return@post
            }
            val id = call.parameters["id"]?.toIntOrNull()
            val params = call.receiveParameters()
            val method = params["_method"]
            when (method) {
                "put" -> {
                    val inspectionDate = params["inspectionDate"] ?: ""
                    val location = params["location"] ?: ""
                    val inspectorName = params["inspectorName"] ?: ""
                    val contentAndReason = params["content"].blankToNull() ?: (params["contentAndReason"] ?: "")
                    if (id != null && inspectionDate.isNotBlank() && location.isNotBlank() &&
                        inspectorName.isNotBlank() && contentAndReason.isNotBlank()) {
                        val updated = maintenanceInspectionRecordService.update(id, params.toMaintenanceRecord(id, session.userId, aircraftService, flightLogService), session.userId)
                        if (updated) {
                            call.respondRedirect("/maintenanceinspections/ui?success=saved")
                        } else {
                            call.respond(HttpStatusCode.NotFound)
                        }
                    } else {
                        call.respond(HttpStatusCode.BadRequest)
                    }
                }
                "delete" -> {
                    if (id != null && maintenanceInspectionRecordService.delete(id, session.userId)) {
                        call.respondRedirect("/maintenanceinspections/ui?success=deleted")
                    } else {
                        call.respond(HttpStatusCode.NotFound)
                    }
                }
                else -> call.respond(HttpStatusCode.BadRequest)
            }
        }
        // 新規作成フォーム用
        post {
            val session = call.sessions.get<UserSession>()
            if (session == null) {
                call.respondRedirect("/login")
                return@post
            }
            val contentType = call.request.contentType()
            if (contentType.match(ContentType.Application.FormUrlEncoded)) {
                val params = call.receiveParameters()
                val inspectionDate = params["inspectionDate"] ?: ""
                val location = params["location"] ?: ""
                val inspectorName = params["inspectorName"] ?: ""
                val contentAndReason = params["contentAndReason"] ?: ""
                val created = maintenanceInspectionRecordService.add(params.toMaintenanceRecord(0, session.userId, aircraftService, flightLogService))
                
                // Send Slack notification for maintenance inspection creation
                try {
                    val userAgent = RequestContextHelper.extractUserAgent(call)
                    val ipAddress = RequestContextHelper.extractIpAddress(call)
                    slackService.sendNotification(
                        action = "点検整備記録作成",
                        username = session.username,
                        userAgent = userAgent,
                        ipAddress = ipAddress,
                        additionalInfo = "点検日: $inspectionDate, 点検者: $inspectorName"
                    )
                } catch (e: Exception) {
                    println("Error: " + "Failed to send Slack notification for maintenance inspection creation" + ": " + e.message)
                }
                
            } else {
                val record = call.receive<MaintenanceInspectionRecord>()
                val created = maintenanceInspectionRecordService.add(record.copy(userId = session.userId))
                
                // Send Slack notification for API maintenance inspection creation
                try {
                    val userAgent = RequestContextHelper.extractUserAgent(call)
                    val ipAddress = RequestContextHelper.extractIpAddress(call)
                    slackService.sendNotification(
                        action = "点検整備記録作成 (API)",
                        username = session.username,
                        userAgent = userAgent,
                        ipAddress = ipAddress,
                        additionalInfo = "点検日: ${record.inspectionDate}, 点検者: ${record.inspectorName}"
                    )
                } catch (e: Exception) {
                    println("Error: " + "Failed to send Slack notification for API maintenance inspection creation" + ": " + e.message)
                }
                
            }
        }
    }
    
    // Maintenance Inspection Record routes
    route("/maintenanceinspections") {
        get("/export.csv") {
            val session = call.sessions.get<UserSession>()
            if (session == null) {
                call.respond(HttpStatusCode.Unauthorized)
                return@get
            }
            val records = maintenanceInspectionRecordService.getAllByUserId(session.userId)
            val aircraftById = aircraftService.getAllByUserId(session.userId).associateBy { it.id }
            val csv = utils.MaintenanceInspectionCsvExporter.export(records, aircraftById)
            call.response.header(HttpHeaders.ContentDisposition, "attachment; filename=\"maintenance-inspections.csv\"")
            call.respondText(csv, ContentType.Text.CSV.withCharset(Charsets.UTF_8))
        }
        get {
            val session = call.sessions.get<UserSession>()
            if (session == null) {
                call.respond(HttpStatusCode.Unauthorized)
                return@get
            }
            call.respond(maintenanceInspectionRecordService.getAllByUserId(session.userId))
        }
        get("/{id}") {
            val session = call.sessions.get<UserSession>()
            if (session == null) {
                call.respond(HttpStatusCode.Unauthorized)
                return@get
            }
            val id = call.parameters["id"]?.toIntOrNull()
            val record = id?.let { maintenanceInspectionRecordService.getByIdAndUserId(it, session.userId) }
            if (record != null) {
                call.respond(record)
            } else {
                call.respond(HttpStatusCode.NotFound)
            }
        }
        post {
            val session = call.sessions.get<UserSession>()
            if (session == null) {
                call.respond(HttpStatusCode.Unauthorized)
                return@post
            }
            val contentType = call.request.contentType()
            if (contentType.match(ContentType.Application.FormUrlEncoded)) {
                val params = call.receiveParameters()
                val inspectionDate = params["inspectionDate"] ?: ""
                val location = params["location"] ?: ""
                val inspectorName = params["inspectorName"] ?: ""
                val contentAndReason = params["contentAndReason"] ?: ""
                val created = maintenanceInspectionRecordService.add(params.toMaintenanceRecord(0, session.userId, aircraftService, flightLogService))
                call.respondRedirect("/maintenanceinspections/ui?success=saved")
            } else {
                val record = call.receive<MaintenanceInspectionRecord>()
                val created = maintenanceInspectionRecordService.add(record.copy(userId = session.userId))
                call.respond(HttpStatusCode.Created, created)
            }
        }
        put("/{id}") {
            val session = call.sessions.get<UserSession>()
            if (session == null) {
                call.respond(HttpStatusCode.Unauthorized)
                return@put
            }
            val id = call.parameters["id"]?.toIntOrNull()
            val record = call.receive<MaintenanceInspectionRecord>()
            if (id != null && maintenanceInspectionRecordService.update(id, record, session.userId)) {
                call.respond(HttpStatusCode.OK)
            } else {
                call.respond(HttpStatusCode.NotFound)
            }
        }
        delete("/{id}") {
            val session = call.sessions.get<UserSession>()
            if (session == null) {
                call.respond(HttpStatusCode.Unauthorized)
                return@delete
            }
            val id = call.parameters["id"]?.toIntOrNull()
            if (id != null && maintenanceInspectionRecordService.delete(id, session.userId)) {
                call.respond(HttpStatusCode.NoContent)
            } else {
                call.respond(HttpStatusCode.NotFound)
            }
        }
    }
}

private fun io.ktor.http.Parameters.toMaintenanceRecord(
    id: Int,
    userId: Int,
    aircraftService: com.opendronediary.service.AircraftService,
    flightLogService: com.opendronediary.service.FlightLogService
): com.opendronediary.model.MaintenanceInspectionRecord {
    val aircraftId = this["aircraftId"]?.toIntOrNull()
    var totalFlightTime = this["totalFlightTime"].blankToNull()
    if (totalFlightTime == null && aircraftId != null) {
        val aircraft = aircraftService.getByIdAndUserId(aircraftId, userId)
        if (aircraft != null) {
            val logs = flightLogService.getAllByUserId(userId).filter { it.aircraftId == aircraftId }
            val minutes = utils.FlightHours.liveTotalMinutes(aircraft.initialTotalMinutes, logs)
            totalFlightTime = utils.FlightTimeCalculator.formatMinutes(minutes)
        }
    }
    // 様式3の内訳（内容・理由）を分けて受け取り、一体化した表示用文字列もあわせて組み立てる。
    // 旧フォーム/API互換のため contentAndReason 単独の送信も内容として扱う。
    val content = this["content"].blankToNull() ?: this["contentAndReason"].blankToNull()
    val reason = this["reason"].blankToNull()
    val composedContentAndReason = when {
        content != null && reason != null -> "$content（理由：$reason）"
        else -> content ?: ""
    }
    return com.opendronediary.model.MaintenanceInspectionRecord(
        id = id,
        inspectionDate = this["inspectionDate"] ?: "",
        location = this["location"] ?: "",
        inspectorName = this["inspectorName"] ?: "",
        contentAndReason = composedContentAndReason,
        userId = userId,
        aircraftId = aircraftId,
        totalFlightTime = totalFlightTime,
        content = content,
        reason = reason,
        replacedParts = this["replacedParts"].blankToNull(),
        notes = this["notes"].blankToNull()
    )
}