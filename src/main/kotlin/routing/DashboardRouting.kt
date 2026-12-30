package routing

import com.opendronediary.model.UserSession
import com.opendronediary.service.AircraftService
import com.opendronediary.service.DailyInspectionRecordService
import com.opendronediary.service.FlightLogService
import com.opendronediary.service.MaintenanceInspectionRecordService
import com.opendronediary.service.PilotService
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.html.respondHtml
import io.ktor.http.content.PartData
import io.ktor.http.content.forEachPart
import io.ktor.server.request.receiveMultipart
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.server.response.respondBytes
import io.ktor.server.response.respondRedirect
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.utils.io.readRemaining
import kotlinx.io.readByteArray
import kotlinx.html.FormEncType
import kotlinx.html.FormMethod
import kotlinx.html.fileInput
import kotlinx.html.form
import kotlinx.html.submitInput
import io.ktor.server.sessions.get
import io.ktor.server.sessions.sessions
import kotlinx.html.lang
import kotlinx.html.a
import kotlinx.html.body
import kotlinx.html.br
import kotlinx.html.div
import kotlinx.html.h1
import kotlinx.html.h2
import kotlinx.html.head
import kotlinx.html.h5
import kotlinx.html.p
import kotlinx.html.small
import kotlinx.html.span
import kotlinx.html.strong
import kotlinx.html.table
import kotlinx.html.tbody
import kotlinx.html.td
import kotlinx.html.th
import kotlinx.html.thead
import kotlinx.html.tr
import utils.DailyInspectionChecklist
import utils.FlightHours
import utils.FlightTimeCalculator
import utils.GTMHelper.addGTMBodyScript
import utils.SpecificFlightCatalog
import java.time.LocalDate

fun Route.configureDashboardRouting(
    aircraftService: AircraftService,
    flightLogService: FlightLogService,
    dailyInspectionRecordService: DailyInspectionRecordService,
    maintenanceInspectionRecordService: MaintenanceInspectionRecordService,
    pilotService: PilotService
) {
    // 全データの一括エクスポート（バックアップ用、自分のデータのみ）
    get("/export/all.zip") {
        val session = call.sessions.get<UserSession>()
        if (session == null) {
            call.respond(HttpStatusCode.Unauthorized)
            return@get
        }
        val aircraft = aircraftService.getAllByUserId(session.userId)
        val aircraftById = aircraft.associateBy { it.id }
        val files = linkedMapOf(
            "aircraft.csv" to utils.AircraftCsvExporter.export(aircraft),
            "pilots.csv" to utils.PilotCsvExporter.export(pilotService.getAllByUserId(session.userId)),
            "flight-records.csv" to utils.FlightLogCsvExporter.export(
                flightLogService.getAllByUserId(session.userId), aircraftById
            ),
            "daily-inspections.csv" to utils.DailyInspectionCsvExporter.export(
                dailyInspectionRecordService.getAllByUserId(session.userId), aircraftById
            ),
            "maintenance-inspections.csv" to utils.MaintenanceInspectionCsvExporter.export(
                maintenanceInspectionRecordService.getAllByUserId(session.userId), aircraftById
            )
        )
        call.response.header(HttpHeaders.ContentDisposition, "attachment; filename=\"open-drone-diary-export.zip\"")
        call.respondBytes(utils.AllDataExporter.zip(files), ContentType("application", "zip"))
    }
    // 全データの一括インポート（復元用、エクスポートしたZIPを自分のデータとして取り込む）
    post("/import/all.zip") {
        val session = call.sessions.get<UserSession>()
        if (session == null) {
            call.respond(HttpStatusCode.Unauthorized)
            return@post
        }
        var zipBytes: ByteArray? = null
        call.receiveMultipart().forEachPart { part ->
            if (part is PartData.FileItem && part.name == "file" && zipBytes == null) {
                zipBytes = part.provider().readRemaining().readByteArray()
            }
            part.dispose()
        }
        val files = zipBytes?.let { utils.AllDataImporter.readZip(it) }.orEmpty()
        if (files.isEmpty()) {
            call.respondHtml(HttpStatusCode.BadRequest) {
                lang = "ja"
                head { bootstrapHead("インポートエラー") }
                body(classes = "d-flex flex-column min-vh-100") {
                    div(classes = "container mt-4 mb-5") {
                        h1(classes = "h3 mb-3") { +"インポートできません" }
                        div(classes = "alert alert-danger") {
                            +"ZIPファイルではないか、取り込めるCSVが含まれていません。エクスポートした「全データZIP」を指定してください。"
                        }
                        a(href = "/dashboard", classes = "btn btn-outline-secondary") { +"ダッシュボードへ戻る" }
                    }
                }
            }
            return@post
        }
        val summary = utils.AllDataImporter.importAll(
            session.userId, files, aircraftService, pilotService,
            flightLogService, dailyInspectionRecordService, maintenanceInspectionRecordService
        )
        call.respondHtml {
            lang = "ja"
            head { bootstrapHead("インポート結果") }
            body(classes = "d-flex flex-column min-vh-100") {
                div(classes = "container mt-4 mb-5") {
                    h1(classes = "h3 mb-3") { +"インポート結果" }
                    table(classes = "table table-sm w-auto") {
                        thead {
                            tr {
                                th { +"種別" }
                                th { +"取り込み件数" }
                                th { +"スキップ件数" }
                            }
                        }
                        tbody {
                            summary.counts.forEach { (kind, count) ->
                                tr {
                                    td { +kind }
                                    td { +"${count.imported}件" }
                                    td { +"${count.skipped}件" }
                                }
                            }
                        }
                    }
                    h2(classes = "h5 mt-4") { +"エラー（${summary.errors.size}件）" }
                    if (summary.errors.isEmpty()) {
                        p { +"エラーはありません。" }
                    } else {
                        table(classes = "table table-sm") {
                            thead {
                                tr {
                                    th { +"ファイル" }
                                    th { +"行番号" }
                                    th { +"理由" }
                                }
                            }
                            tbody {
                                summary.errors.forEach { error ->
                                    tr {
                                        td { +error.file }
                                        td { +error.row.toString() }
                                        td { +error.reason }
                                    }
                                }
                            }
                        }
                    }
                    a(href = "/dashboard", classes = "btn btn-primary") { +"ダッシュボードへ" }
                }
            }
        }
    }
    get("/dashboard") {
        val session = call.sessions.get<UserSession>()
        if (session == null) {
            call.respondRedirect("/login")
            return@get
        }
        val aircraft = aircraftService.getAllByUserId(session.userId)
        val logs = flightLogService.getAllByUserId(session.userId)
        val maintenance = maintenanceInspectionRecordService.getAllByUserId(session.userId)
        val inspections = dailyInspectionRecordService.getAllByUserId(session.userId)
        val statuses = FlightHours.statuses(aircraft, logs, maintenance)
        val attentionStatuses = FlightHours.attentionStatuses(statuses)
        val monthPrefix = LocalDate.now().toString().substring(0, 7)
        val monthLogs = logs.filter { it.flightDate.startsWith(monthPrefix) }
        val monthMinutes = monthLogs.sumOf { FlightHours.flightMinutes(it) }
        val specificCount = logs.count { SpecificFlightCatalog.isSpecificFlight(it.specificFlight) }
        val abnormalCount = inspections.count { DailyInspectionChecklist.abnormalLabels(it.checklistValues()).isNotEmpty() }
        val aircraftById = aircraft.associateBy { it.id }

        call.respondHtml {
            lang = "ja"
            head { bootstrapHead("ダッシュボード") }
            body(classes = "d-flex flex-column min-vh-100") {
                addGTMBodyScript()
                div(classes = "container mt-4 mb-5") {
                    div(classes = "d-flex flex-wrap justify-content-between align-items-center gap-3 mb-4") {
                        div {
                            p(classes = "text-success fw-semibold small text-uppercase mb-1") { +"OpenDroneDiary" }
                            h1(classes = "h3 mb-0") { +"飛行日誌ダッシュボード" }
                        }
                        div(classes = "d-flex flex-wrap gap-2") {
                            a(href = "/", classes = "btn btn-outline-secondary btn-sm me-2") { +"トップ" }
                            a(href = "/flightlogs/export.csv", classes = "btn btn-outline-success btn-sm me-2") { +"飛行記録CSV" }
                            a(href = "/export/all.zip", classes = "btn btn-outline-success btn-sm") { +"全データZIP" }
                        }
                    }
                    form(action = "/import/all.zip", method = FormMethod.post, encType = FormEncType.multipartFormData, classes = "card card-body mb-4") {
                        h2(classes = "h6 mb-1") { +"全データZIPのインポート" }
                        p(classes = "text-muted small mb-2") {
                            +"エクスポートした「全データZIP」からデータを復元します。既に登録済みのデータは重複として取り込みません。"
                        }
                        div(classes = "d-flex flex-wrap gap-2") {
                            fileInput(classes = "form-control w-auto") {
                                name = "file"
                                accept = ".zip"
                                required = true
                            }
                            submitInput(classes = "btn btn-outline-success") { value = "取り込む" }
                        }
                    }
                    div(classes = "alert alert-success border-0 mb-4") {
                        +"特定飛行では、飛行記録・日常点検記録・点検整備記録を機体ごとに記載し、飛行時に携行します（航空法第132条の89）。電子データでもかまいません。"
                    }
                    if (attentionStatuses.isNotEmpty()) {
                        val hasOverdue = attentionStatuses.any { it.level == "overdue" }
                        div(classes = if (hasOverdue) "alert alert-danger mb-4" else "alert alert-warning mb-4") {
                            div(classes = "d-flex flex-wrap justify-content-between align-items-center gap-2") {
                                div {
                                    strong { +(if (hasOverdue) "点検時期を過ぎている機体があります" else "まもなく点検時期の機体があります") }
                                    br()
                                    +attentionStatuses.joinToString("、") { status ->
                                        val label = if (status.level == "overdue") "点検時期を過ぎています" else "まもなく点検時期"
                                        "${status.aircraft.registrationSymbol}（$label）"
                                    }
                                }
                                a(href = "/maintenanceinspections/ui", classes = "btn btn-sm btn-dark") { +"点検整備を記録する" }
                            }
                        }
                    }
                    div(classes = "card mb-4") {
                        div(classes = "card-body") {
                            div(classes = "d-flex flex-wrap justify-content-between align-items-center gap-3 mb-3") {
                                div {
                                    h2(classes = "h5 mb-1") { +"すぐに記録する" }
                                    p(classes = "text-muted small mb-0") { +"飛行後の記録や、飛行前の点検をすぐに追加できます。" }
                                }
                            }
                            div(classes = "d-flex flex-wrap gap-2") {
                                a(href = "/flightlogs/ui", classes = "btn btn-primary") { +"＋ 飛行記録" }
                                a(href = "/dailyinspections/ui", classes = "btn btn-outline-primary") { +"日常点検" }
                                a(href = "/maintenanceinspections/ui", classes = "btn btn-outline-primary") { +"点検整備" }
                                a(href = "/aircraft/ui", classes = "btn btn-outline-secondary") { +"機体台帳" }
                            }
                        }
                    }
                    div(classes = "row g-3 mb-4") {
                        summaryCard("機体", aircraft.size.toString(), "台帳")
                        summaryCard("今月の飛行", monthLogs.size.toString() + "回", FlightTimeCalculator.formatMinutes(monthMinutes))
                        summaryCard("特定飛行の記録", specificCount.toString(), "件")
                        summaryCard("異常ありの日常点検", abnormalCount.toString(), "件")
                    }
                    div(classes = "card mb-4") {
                        div(classes = "card-header") {
                            h2(classes = "h5 mb-0") { +"点検の目安" }
                        }
                        div(classes = "card-body") {
                            if (statuses.isEmpty()) {
                                p { +"機体が未登録です。" }
                                a(href = "/aircraft/ui", classes = "btn btn-primary btn-sm") { +"機体を登録" }
                            } else {
                                p(classes = "text-muted small") {
                                    +"メーカー指定がなければ、点検整備は20時間ごとが目安です。期限が近い機体から確認してください。"
                                }
                                div(classes = "table-responsive") {
                                    table(classes = "table table-sm align-middle") {
                                        thead {
                                            tr {
                                                th { +"登録記号" }
                                                th { +"製造後の総飛行時間" }
                                                th { +"点検後" }
                                                th { +"状態" }
                                                th { +"" }
                                            }
                                        }
                                        tbody {
                                            statuses.sortedBy { it.remainingMinutes }.forEach { status ->
                                                tr {
                                                    td { +status.aircraft.registrationSymbol }
                                                    td { +FlightTimeCalculator.formatMinutes(status.totalMinutes) }
                                                    td { +FlightTimeCalculator.formatMinutes(status.minutesSinceMaintenance) }
                                                    td {
                                                        val (css, text) = when (status.level) {
                                                            "overdue" -> "badge bg-danger" to "点検時期を過ぎています"
                                                            "due_soon" -> "badge bg-warning text-dark" to "まもなく点検時期"
                                                            "no_record" -> "badge bg-secondary" to "点検記録なし"
                                                            else -> "badge bg-success" to "余裕あり"
                                                        }
                                                        span(classes = css) { +text }
                                                        status.lastMaintenanceDate?.let {
                                                            br()
                                                            small(classes = "text-muted") { +"前回: $it" }
                                                        }
                                                    }
                                                    td {
                                                        if (status.level == "overdue" || status.level == "due_soon") {
                                                            a(href = "/maintenanceinspections/ui?aircraftId=${status.aircraft.id}", classes = "btn btn-sm btn-outline-danger me-2") {
                                                                +"点検整備を記録"
                                                            }
                                                        }
                                                        a(href = "/aircraft/ui/${status.aircraft.id}/carry", classes = "btn btn-sm btn-outline-primary") {
                                                            +"携行用"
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
                    div(classes = "card") {
                        div(classes = "card-header") {
                            h2(classes = "h5 mb-0") { +"最近の飛行" }
                        }
                        div(classes = "card-body") {
                            if (logs.isEmpty()) {
                                p { +"飛行記録はまだありません。" }
                            } else {
                                div(classes = "table-responsive") {
                                    table(classes = "table table-sm") {
                                        thead {
                                            tr {
                                                th { +"日付" }
                                                th { +"機体" }
                                                th { +"操縦者" }
                                                th { +"飛行時間" }
                                                th { +"区分" }
                                            }
                                        }
                                        tbody {
                                            logs.sortedByDescending { it.flightDate }.take(8).forEach { log ->
                                                tr {
                                                    td { +log.flightDate }
                                                    td { +(log.aircraftId?.let { aircraftById[it]?.registrationSymbol } ?: "未設定") }
                                                    td { +log.pilotName }
                                                    td { +(log.totalFlightTime ?: log.flightDuration ?: "—") }
                                                    td { +(SpecificFlightCatalog.format(log.specificFlight).ifBlank { "—" }) }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            a(href = "/flightlogs/ui", classes = "btn btn-primary btn-sm") { +"飛行記録へ" }
                        }
                    }
                }
            }
        }
    }
}

private fun kotlinx.html.DIV.summaryCard(title: String, value: String, detail: String) {
    div(classes = "col-md-3") {
        div(classes = "card h-100 summary-card") {
            div(classes = "card-body") {
                h5(classes = "card-title text-muted small fw-semibold mb-2") { +title }
                p(classes = "display-6 fw-semibold mb-1") { +value }
                small(classes = "text-muted") { +detail }
            }
        }
    }
}
