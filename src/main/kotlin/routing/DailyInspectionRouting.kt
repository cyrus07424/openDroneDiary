package routing

import io.ktor.server.response.*
import io.ktor.server.routing.*
import io.ktor.server.request.*
import io.ktor.server.sessions.*
import io.ktor.http.*
import com.opendronediary.model.DailyInspectionRecord
import com.opendronediary.model.UserSession
import com.opendronediary.service.DailyInspectionRecordService
import com.opendronediary.service.SlackService
import io.ktor.server.html.respondHtml
import kotlinx.html.*
import utils.GTMHelper.addGTMBodyScript
import utils.RequestContextHelper
import routing.bootstrapHead
import routing.addFormSubmissionModal

fun Route.configureDailyInspectionRouting(
    dailyInspectionRecordService: DailyInspectionRecordService,
    slackService: SlackService,
    aircraftService: com.opendronediary.service.AircraftService,
    flightLogService: com.opendronediary.service.FlightLogService,
    pilotService: com.opendronediary.service.PilotService
) {
    // Daily Inspection Record UI routes
    route("/dailyinspections/ui") {
        get {
            val session = call.sessions.get<UserSession>()
            if (session == null) {
                call.respondRedirect("/login")
                return@get
            }
            val dailyInspectionRecords = dailyInspectionRecordService.getAllByUserId(session.userId)
            val aircraft = aircraftService.getAllByUserId(session.userId)
            val pilots = pilotService.getAllByUserId(session.userId)
            val aircraftById = aircraft.associateBy { it.id }
            call.respondHtml {
                head { bootstrapHead("日常点検記録一覧") }
                body {
                    addGTMBodyScript()
                    div(classes = "container mt-5") {
                        successAlert(call.request.queryParameters["success"])
                        div(classes = "row") {
                            div(classes = "col-12") {
                                div(classes = "card") {
                                    div(classes = "card-header d-flex justify-content-between align-items-center") {
                                        h1(classes = "card-title mb-0") { +"日常点検記録一覧" }
                                        div {
                                            a(href = "/dailyinspections/export.csv", classes = "btn btn-outline-success btn-sm me-2") { +"CSV" }
                                            a(href = "/", classes = "btn btn-outline-primary btn-sm") { +"トップへ" }
                                        }
                                    }
                                    div(classes = "card-body") {
                                        if (dailyInspectionRecords.isEmpty()) {
                                            div(classes = "alert alert-info") { +"まだ日常点検記録がありません。下のフォームから新規作成してください。" }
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
                                                            th { +"点検結果" }
                                                            th { +"特記事項" }
                                                            th(classes = "text-center") { +"操作" }
                                                        }
                                                    }
                                                    tbody {
                                                        dailyInspectionRecords.forEach { record ->
                                                            tr {
                                                                td { +"${record.id}" }
                                                                td { +record.inspectionDate }
                                                                td { +record.location }
                                                                td { +record.inspectorName }
                                                                td { +(record.aircraftId?.let { aircraftById[it]?.registrationSymbol } ?: "—") }
                                                                td {
                                                                    val abnormal = utils.DailyInspectionChecklist.abnormalLabels(record.checklistValues())
                                                                    if (abnormal.isNotEmpty()) {
                                                                        +"異常: ${abnormal.joinToString("、")}"
                                                                    } else if (record.checklistValues().values.any { it != null }) {
                                                                        +"異常なし"
                                                                    } else {
                                                                        +record.inspectionResult
                                                                    }
                                                                }
                                                                td {
                                                                    +(record.inspectionResult.ifBlank { "—" })
                                                                }
                                                                td(classes = "text-center") {
                                                                    a(href = "/dailyinspections/ui/${record.id}", classes = "btn btn-sm btn-outline-primary me-2") { +"編集" }
                                                                    form(action = "/dailyinspections/ui/${record.id}/copy", method = FormMethod.post, classes = "d-inline me-2") {
                                                                        submitInput(classes = "btn btn-sm btn-outline-secondary") { value = "複製" }
                                                                    }
                                                                    form(action = "/dailyinspections/ui/${record.id}", method = FormMethod.post, classes = "d-inline") {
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
                                        h2(classes = "card-title mb-0") { +"新規日常点検記録作成" }
                                    }
                                    div(classes = "card-body") {
                                        form(action = "/dailyinspections", method = FormMethod.post) {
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
                                                        locationSuggestions(dailyInspectionRecords.map { it.location }),
                                                        null,
                                                        "daily-location-history"
                                                    )
                                                }
                                            }
                                            div(classes = "row") {
                                                div(classes = "col-md-6 mb-3") {
                                                    label(classes = "form-label") { +"実施者の氏名"; requiredBadge() }
                                                    inspectorNameInput(pilots, null, "daily-inspector-pilots")
                                                }
                                                div(classes = "col-md-6 mb-3") {
                                                    label(classes = "form-label") { +"特記事項" }
                                                    textArea(classes = "form-control") { 
                                                        name = "inspectionResult"
                                                        placeholder = "異常の内容など。なければ空欄で構いません"
                                                        attributes["rows"] = "3"
                                                    }
                                                }
                                            }
                                            aircraftSelectField(aircraft, null)
                                            dailyChecklistFields(null)
                                            div(classes = "d-grid") {
                                                submitInput(classes = "btn btn-success") { value = "日常点検記録を追加" }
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
            val record = id?.let { dailyInspectionRecordService.getByIdAndUserId(it, session.userId) }
            val aircraft = aircraftService.getAllByUserId(session.userId)
            val pilots = pilotService.getAllByUserId(session.userId)
            val locationHistory = locationSuggestions(
                dailyInspectionRecordService.getDistinctLocationsByUserId(session.userId)
            )
            if (record == null) {
                call.respond(HttpStatusCode.NotFound)
                return@get
            }
            call.respondHtml {
                head { bootstrapHead("日常点検記録編集") }
                body {
                    addGTMBodyScript()
                    div(classes = "container mt-5") {
                        div(classes = "row justify-content-center") {
                            div(classes = "col-md-8") {
                                div(classes = "card") {
                                    div(classes = "card-header d-flex justify-content-between align-items-center") {
                                        h1(classes = "card-title mb-0") { +"日常点検記録編集" }
                                        a(href = "/dailyinspections/ui", classes = "btn btn-outline-light btn-sm me-2") { +"一覧へ戻る" }
                                    }
                                    div(classes = "card-body") {
                                        form(action = "/dailyinspections/ui/${record.id}", method = FormMethod.post) {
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
                                                    inspectionLocationInput(locationHistory, record.location, "daily-location-history-edit")
                                                }
                                            }
                                            div(classes = "row") {
                                                div(classes = "col-md-6 mb-3") {
                                                    label(classes = "form-label") { +"実施者の氏名"; requiredBadge() }
                                                    inspectorNameInput(pilots, record.inspectorName, "daily-inspector-pilots-edit")
                                                }
                                                div(classes = "col-md-6 mb-3") {
                                                    label(classes = "form-label") { +"特記事項" }
                                                    textArea(classes = "form-control") { 
                                                        name = "inspectionResult"
                                                        attributes["rows"] = "3"
                                                        +record.inspectionResult
                                                    }
                                                }
                                            }
                                            aircraftSelectField(aircraft, record.aircraftId)
                                            dailyChecklistFields(record)
                                            div(classes = "d-grid gap-2 d-md-block") {
                                                submitInput(classes = "btn btn-primary") { value = "更新" }
                                            }
                                        }
                                        hr()
                                        form(action = "/dailyinspections/ui/${record.id}", method = FormMethod.post) {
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
            val source = id?.let { dailyInspectionRecordService.getByIdAndUserId(it, session.userId) }
            if (source == null) {
                call.respond(HttpStatusCode.NotFound)
                return@post
            }
            // 点検日は複製先の実施日として当日を初期値にし、編集画面で確認・修正してもらう
            val copied = dailyInspectionRecordService.add(
                source.copy(
                    id = 0,
                    inspectionDate = java.time.LocalDate.now().toString(),
                    createdAt = null,
                    updatedAt = null
                )
            )
            call.respondRedirect("/dailyinspections/ui/${copied.id}")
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
                    if (id != null && inspectionDate.isNotBlank() && location.isNotBlank() && inspectorName.isNotBlank()) {
                        val updated = dailyInspectionRecordService.update(id, params.bindDailyInspection(id, session.userId), session.userId)
                        if (updated) {
                            call.respondRedirect("/dailyinspections/ui?success=saved")
                        } else {
                            call.respond(HttpStatusCode.NotFound)
                        }
                    } else {
                        call.respond(HttpStatusCode.BadRequest)
                    }
                }
                "delete" -> {
                    if (id != null && dailyInspectionRecordService.delete(id, session.userId)) {
                        call.respondRedirect("/dailyinspections/ui?success=deleted")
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
                val created = dailyInspectionRecordService.add(params.bindDailyInspection(0, session.userId))
                
                // Send Slack notification for daily inspection creation
                try {
                    val userAgent = RequestContextHelper.extractUserAgent(call)
                    val ipAddress = RequestContextHelper.extractIpAddress(call)
                    slackService.sendNotification(
                        action = "日常点検記録作成",
                        username = session.username,
                        userAgent = userAgent,
                        ipAddress = ipAddress,
                        additionalInfo = "点検日: $inspectionDate, 点検者: $inspectorName"
                    )
                } catch (e: Exception) {
                    println("Error: " + "Failed to send Slack notification for daily inspection creation" + ": " + e.message)
                }
                
            } else {
                val record = call.receive<DailyInspectionRecord>()
                val created = dailyInspectionRecordService.add(record.copy(userId = session.userId))
                
                // Send Slack notification for API daily inspection creation
                try {
                    val userAgent = RequestContextHelper.extractUserAgent(call)
                    val ipAddress = RequestContextHelper.extractIpAddress(call)
                    slackService.sendNotification(
                        action = "日常点検記録作成 (API)",
                        username = session.username,
                        userAgent = userAgent,
                        ipAddress = ipAddress,
                        additionalInfo = "点検日: ${record.inspectionDate}, 点検者: ${record.inspectorName}"
                    )
                } catch (e: Exception) {
                    println("Error: " + "Failed to send Slack notification for API daily inspection creation" + ": " + e.message)
                }
                
            }
        }
    }
    
    // Daily Inspection Record routes
    route("/dailyinspections") {
        get("/export.csv") {
            val session = call.sessions.get<UserSession>()
            if (session == null) {
                call.respond(HttpStatusCode.Unauthorized)
                return@get
            }
            val records = dailyInspectionRecordService.getAllByUserId(session.userId)
            val aircraftById = aircraftService.getAllByUserId(session.userId).associateBy { it.id }
            val csv = utils.DailyInspectionCsvExporter.export(records, aircraftById)
            call.response.header(HttpHeaders.ContentDisposition, "attachment; filename=\"daily-inspections.csv\"")
            call.respondText(csv, ContentType.Text.CSV.withCharset(Charsets.UTF_8))
        }
        get {
            val session = call.sessions.get<UserSession>()
            if (session == null) {
                call.respond(HttpStatusCode.Unauthorized)
                return@get
            }
            call.respond(dailyInspectionRecordService.getAllByUserId(session.userId))
        }
        get("/{id}") {
            val session = call.sessions.get<UserSession>()
            if (session == null) {
                call.respond(HttpStatusCode.Unauthorized)
                return@get
            }
            val id = call.parameters["id"]?.toIntOrNull()
            val record = id?.let { dailyInspectionRecordService.getByIdAndUserId(it, session.userId) }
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
                val created = dailyInspectionRecordService.add(params.bindDailyInspection(0, session.userId))
                call.respondRedirect("/dailyinspections/ui?success=saved")
            } else {
                val record = call.receive<DailyInspectionRecord>()
                val created = dailyInspectionRecordService.add(record.copy(userId = session.userId))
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
            val record = call.receive<DailyInspectionRecord>()
            if (id != null && dailyInspectionRecordService.update(id, record, session.userId)) {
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
            if (id != null && dailyInspectionRecordService.delete(id, session.userId)) {
                call.respond(HttpStatusCode.NoContent)
            } else {
                call.respond(HttpStatusCode.NotFound)
            }
        }
    }
}