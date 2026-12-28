package routing

import com.opendronediary.model.Aircraft
import com.opendronediary.model.DailyInspectionRecord
import com.opendronediary.model.FlightLog
import com.opendronediary.model.Pilot
import com.opendronediary.service.PilotService
import io.ktor.http.Parameters
import kotlinx.html.FlowContent
import kotlinx.html.InputType
import kotlinx.html.a
import kotlinx.html.br
import kotlinx.html.button
import kotlinx.html.checkBoxInput
import kotlinx.html.dataList
import kotlinx.html.div
import kotlinx.html.h5
import kotlinx.html.id
import kotlinx.html.label
import kotlinx.html.numberInput
import kotlinx.html.option
import kotlinx.html.p
import kotlinx.html.radioInput
import kotlinx.html.script
import kotlinx.html.select
import kotlinx.html.small
import kotlinx.html.span
import kotlinx.html.table
import kotlinx.html.tbody
import kotlinx.html.td
import kotlinx.html.textArea
import kotlinx.html.textInput
import kotlinx.html.th
import kotlinx.html.thead
import kotlinx.html.tr
import kotlinx.html.unsafe
import utils.DailyInspectionChecklist
import utils.SafetyMatterTemplates
import utils.WeatherCatalog
import utils.ProhibitedAreaActCatalog
import utils.SpecificFlightCatalog

fun String?.blankToNull(): String? = this?.trim()?.ifEmpty { null }

/**
 * 点検系フォームの「実施者の氏名」入力欄。
 * 登録済みパイロットがいれば datalist で氏名を候補提示し、表記ゆれを防ぐ。
 * 保存形式は従来どおり氏名の文字列で、未登録の実施者も自由入力できる。
 */
fun FlowContent.inspectorNameInput(pilots: List<Pilot>, currentValue: String?, listId: String) {
    textInput(classes = "form-control") {
        name = "inspectorName"
        placeholder = "実施者の氏名を入力してください"
        required = true
        if (currentValue != null) {
            value = currentValue
        }
        if (pilots.isNotEmpty()) {
            attributes["list"] = listId
        }
    }
    if (pilots.isNotEmpty()) {
        dataList {
            id = listId
            pilots.forEach { pilot ->
                option {
                    value = pilot.name
                }
            }
        }
        small(classes = "form-text text-muted") { +"登録済みパイロットから選べます。未登録の方はそのまま入力してください。" }
    }
}

/** 過去の記録から場所の候補を作る。前後の空白を取り除き、重複を除いて並べ替える。 */
fun locationSuggestions(locations: Collection<String>): List<String> =
    locations.map { it.trim() }.filter { it.isNotEmpty() }.distinct().sorted()

/**
 * 点検系フォームの「場所」入力欄。
 * 過去に記録した場所があれば datalist で候補提示し、再入力の手間を減らす（候補は提示のみで、入力値そのものは制限しない）。
 * 保存形式は従来どおり場所の文字列で、新しい場所も自由入力できる。
 */
fun FlowContent.inspectionLocationInput(locations: List<String>, currentValue: String?, listId: String) {
    textInput(classes = "form-control") {
        name = "location"
        placeholder = "点検場所を入力してください"
        required = true
        if (currentValue != null) {
            value = currentValue
        }
        if (locations.isNotEmpty()) {
            attributes["list"] = listId
        }
    }
    if (locations.isNotEmpty()) {
        dataList {
            id = listId
            locations.forEach { location ->
                option {
                    value = location
                }
            }
        }
        small(classes = "form-text text-muted") { +"過去に記録した場所から選べます。新しい場所はそのまま入力してください。" }
    }
}

fun FlightLog.bindFlightCompliance(params: Parameters, pilotService: PilotService, userId: Int): FlightLog {
    val fromForm = params["skillCertificateNumber"].blankToNull()
    val resolvedSkill = fromForm ?: pilotId?.let { pilotService.getByIdAndUserId(it, userId)?.skillCertificateNumber }
    return copy(
        aircraftId = params["aircraftId"]?.toIntOrNull(),
        flightPurpose = params["flightPurpose"].blankToNull(),
        flightRoute = params["flightRoute"].blankToNull(),
        specificFlight = SpecificFlightCatalog.store(params.getAll("specificFlight") ?: emptyList()),
        prohibitedAreaActChecks = ProhibitedAreaActCatalog.store(params.getAll("prohibitedAreaActChecks") ?: emptyList()),
        safetyMatters = params["safetyMatters"].blankToNull(),
        skillCertificateNumber = resolvedSkill.blankToNull(),
        permissionNumber = params["permissionNumber"].blankToNull()
    )
}

/** 天候・風況（天候・風向・風速・気温）をフォーム値から取り込む。いずれも任意項目。 */
fun FlightLog.bindWeatherDetails(params: Parameters): FlightLog = copy(
    weather = WeatherCatalog.normalize(params["weather"]),
    windDirection = WeatherCatalog.normalizeWindDirection(params["windDirection"]),
    windSpeed = WeatherCatalog.normalizeWindSpeed(params["windSpeed"]),
    temperature = WeatherCatalog.normalizeTemperature(params["temperature"])
)

/**
 * 天候・風況の入力欄（作成・編集フォーム共通）。
 * 天候は選択式、風向・風速は自由記入。いずれも任意で、未入力でも保存できる。
 */
fun FlowContent.weatherFields(log: FlightLog?) {
    div(classes = "row") {
        div(classes = "col-md-4 mb-3") {
            label(classes = "form-label") { +"天候（任意）" }
            select(classes = "form-select") {
                name = "weather"
                option {
                    value = ""
                    +"選択しない"
                }
                WeatherCatalog.all.forEach { weatherOption ->
                    option {
                        value = weatherOption
                        if (log?.weather == weatherOption) selected = true
                        +weatherOption
                    }
                }
            }
        }
        div(classes = "col-md-4 mb-3") {
            label(classes = "form-label") { +"風向（任意）" }
            textInput(classes = "form-control") {
                name = "windDirection"
                value = log?.windDirection ?: ""
                placeholder = "例: 北東"
                attributes["maxlength"] = "50"
            }
        }
        div(classes = "col-md-4 mb-3") {
            label(classes = "form-label") { +"風速 m/s（任意）" }
            textInput(classes = "form-control") {
                name = "windSpeed"
                value = log?.windSpeed ?: ""
                placeholder = "例: 3.5"
                attributes["maxlength"] = "20"
            }
        }
        div(classes = "col-md-4 mb-3") {
            label(classes = "form-label") { +"気温 ℃（任意）" }
            textInput(classes = "form-control") {
                name = "temperature"
                value = log?.temperature ?: ""
                placeholder = "例: 18"
                attributes["maxlength"] = "20"
            }
        }
    }
}

/** 連続飛行（バッテリー交換等の電源停止を挟んだ1飛行）をフォーム値から取り込む。 */
fun FlightLog.bindContinuousFlight(params: Parameters): FlightLog = copy(
    continuousFlight = params["continuousFlight"] != null,
    powerOffMinutes = params["powerOffMinutes"]?.toIntOrNull()?.coerceIn(0, 24 * 60)
)

/**
 * 連続飛行の入力欄（作成・編集フォーム共通）。
 * チェックした場合、飛行時間は離陸〜着陸の時刻差から電源停止時間を差し引いた正味飛行時間になる。
 */
fun FlowContent.continuousFlightFields(log: FlightLog?) {
    div(classes = "row") {
        div(classes = "col-md-6 mb-3") {
            div(classes = "form-check") {
                checkBoxInput(classes = "form-check-input") {
                    name = "continuousFlight"
                    value = "1"
                    id = "continuousFlight"
                    checked = log?.continuousFlight == true
                }
                label(classes = "form-check-label") {
                    htmlFor = "continuousFlight"
                    +"バッテリー交換等の電源停止を挟んだ連続飛行（1飛行として記録）"
                }
            }
            div(classes = "form-text") {
                +"単一の飛行エリア内で同一の飛行内容を連続して行う場合に、最初の離陸から最後の着陸までを1行で記録できます。"
            }
        }
        div(classes = "col-md-4 mb-3") {
            label(classes = "form-label") {
                htmlFor = "powerOffMinutes"
                +"電源停止時間 分（任意）"
            }
            numberInput(classes = "form-control") {
                name = "powerOffMinutes"
                id = "powerOffMinutes"
                value = log?.powerOffMinutes?.toString() ?: ""
                placeholder = "例: 10"
                min = "0"
                max = "1440"
            }
            div(classes = "form-text") {
                +"入力すると、飛行時間は時刻差からこの時間を差し引いた正味飛行時間で記録されます（飛行時間を手入力した場合はそちらが優先されます）。"
            }
        }
    }
}

/** 様式1の不具合記事欄（発生年月日・処置年月日・確認者氏名）をフォーム値から取り込む。 */
fun FlightLog.bindIssueDetails(params: Parameters): FlightLog = copy(
    issueOccurredDate = params["issueOccurredDate"].blankToNull(),
    issueResolvedDate = params["issueResolvedDate"].blankToNull(),
    issueConfirmer = params["issueConfirmer"].blankToNull()
)

fun Parameters.bindDailyInspection(id: Int, userId: Int): DailyInspectionRecord {
    val values = DailyInspectionChecklist.items.associate { item ->
        val raw = this[item.field].blankToNull()
        item.field to raw?.takeIf { DailyInspectionChecklist.isKnown(it) }
    }
    return DailyInspectionRecord(
        id = id,
        inspectionDate = this["inspectionDate"] ?: "",
        location = this["location"] ?: "",
        inspectorName = this["inspectorName"] ?: "",
        inspectionResult = this["inspectionResult"].blankToNull() ?: "",
        userId = userId,
        aircraftId = this["aircraftId"]?.toIntOrNull(),
        airframeResult = values["airframeResult"],
        propellerResult = values["propellerResult"],
        frameResult = values["frameResult"],
        communicationResult = values["communicationResult"],
        propulsionResult = values["propulsionResult"],
        powerResult = values["powerResult"],
        automaticControlResult = values["automaticControlResult"],
        controllerResult = values["controllerResult"],
        batteryResult = values["batteryResult"]
    )
}

fun FlowContent.aircraftSelectField(aircraft: List<Aircraft>, selectedId: Int?) {
    div(classes = "mb-3") {
        label(classes = "form-label") { +"機体（登録記号）" }
        select(classes = "form-select") {
            name = "aircraftId"
            option {
                value = ""
                +"選択しない"
            }
            aircraft.forEach { craft ->
                option {
                    value = craft.id.toString()
                    if (craft.id == selectedId) selected = true
                    +craft.displayName()
                }
            }
        }
        p(classes = "form-text mb-0") {
            +"飛行日誌は機体ごとに残します。"
            a(href = "/aircraft/ui", classes = "ms-1") { +"機体台帳" }
            br()
            span(classes = "text-warning") {
                +"「選択しない」のまま保存すると、様式1の機体別記載・総飛行時間の集計・機体別出力の対象外になります。"
            }
        }
    }
}

fun FlowContent.flightComplianceFields(aircraft: List<Aircraft>, log: FlightLog?) {
    val selectedCodes = SpecificFlightCatalog.parse(log?.specificFlight)
    div(classes = "card border-success mb-4") {
        div(classes = "card-header bg-success text-white") {
            h5(classes = "mb-0") { +"飛行日誌の記載事項" }
        }
        div(classes = "card-body") {
            p(classes = "text-muted small") {
                +"航空法の飛行記録（様式1）に合わせた項目です。特定飛行では記載と携行が必要です。"
            }
            aircraftSelectField(aircraft, log?.aircraftId)
            div(classes = "row") {
                div(classes = "col-md-6 mb-3") {
                    label(classes = "form-label") { +"飛行の目的" }
                    textInput(classes = "form-control") {
                        name = "flightPurpose"
                        value = log?.flightPurpose ?: ""
                        placeholder = "例: 空撮、測量、訓練、農薬散布"
                    }
                }
                div(classes = "col-md-6 mb-3") {
                    label(classes = "form-label") { +"技能証明番号" }
                    textInput(classes = "form-control") {
                        name = "skillCertificateNumber"
                        value = log?.skillCertificateNumber ?: ""
                        placeholder = "未入力なら登録パイロットの番号を転記"
                    }
                }
            }
            div(classes = "mb-3") {
                label(classes = "form-label") { +"飛行の経路" }
                textArea(classes = "form-control") {
                    name = "flightRoute"
                    rows = "2"
                    placeholder = "例: 離着陸地点の周辺、東西に往復"
                    +(log?.flightRoute ?: "")
                }
            }
            div(classes = "mb-3") {
                label(classes = "form-label") { +"飛行禁止空域・飛行の方法" }
                SpecificFlightCatalog.all.groupBy { it.group }.forEach { (group, categories) ->
                    small(classes = "text-muted d-block mt-2") { +group }
                    div(classes = "row") {
                        categories.forEach { category ->
                            div(classes = "col-md-6") {
                                div(classes = "form-check") {
                                    val boxId = "specific-${category.code}"
                                    checkBoxInput(classes = "form-check-input") {
                                        name = "specificFlight"
                                        value = category.code
                                        id = boxId
                                        checked = category.code in selectedCodes
                                    }
                                    label(classes = "form-check-label") {
                                        htmlFor = boxId
                                        +category.label
                                    }
                                }
                            }
                        }
                    }
                }
            }
            div(classes = "row") {
                div(classes = "col-md-6 mb-3") {
                    label(classes = "form-label") {
                        htmlFor = "safetyMatters"
                        +"飛行の安全に影響のあった事項"
                    }
                    textArea(classes = "form-control") {
                        id = "safetyMatters"
                        name = "safetyMatters"
                        rows = "2"
                        placeholder = "なければ「なし」"
                        +(log?.safetyMatters ?: "")
                    }
                    div(classes = "form-text") {
                        +"記載例: 当日の気象状況（降雨・強風・気温など）、飛行中の急な気象変化、機体の不具合など、安全に影響があった事項を書いてください。下のボタンで記載例を入力欄へ挿入できます。"
                    }
                    div(classes = "mt-2") {
                        SafetyMatterTemplates.all.forEach { template ->
                            button(classes = "btn btn-sm btn-outline-secondary me-1 mb-1", type = kotlinx.html.ButtonType.button) {
                                attributes["data-safety-template"] = template
                                +"例: $template"
                            }
                        }
                    }
                    script {
                        unsafe {
                            +"""
                                document.querySelectorAll('[data-safety-template]').forEach(function (btn) {
                                    btn.addEventListener('click', function () {
                                        var field = document.getElementById('safetyMatters');
                                        if (!field) return;
                                        var text = btn.getAttribute('data-safety-template');
                                        var current = field.value.trim();
                                        if (!current || current === 'なし') {
                                            field.value = text;
                                        } else if (!current.includes(text)) {
                                            field.value = current + '\n' + text;
                                        }
                                        field.focus();
                                    });
                                });
                            """.trimIndent()
                        }
                    }
                }
                div(classes = "col-md-6 mb-3") {
                    label(classes = "form-label") { +"飛行許可・承認番号（任意）" }
                    textInput(classes = "form-control") {
                        name = "permissionNumber"
                        value = log?.permissionNumber ?: ""
                        placeholder = "国交省の許可・承認を受けた飛行の場合"
                    }
                }
            }
            p(classes = "form-text mb-0") {
                +"製造後の総飛行時間は、機体を選ぶと保存時に自動計算されます。"
            }
        }
    }
}

/**
 * 小型無人機等飛行禁止法の飛行前確認カード。
 * 航空法（様式1）のカードとは分け、飛行のたびに確認して記録するための項目。
 * 確認を促すための表示で、法令への適合を判定・保証するものではない。
 */
fun FlowContent.prohibitedAreaActFields(log: FlightLog?) {
    val selectedCodes = ProhibitedAreaActCatalog.parse(log?.prohibitedAreaActChecks)
    div(classes = "card border-warning mb-4") {
        div(classes = "card-header bg-warning text-dark") {
            h5(classes = "mb-0") { +"小型無人機等飛行禁止法の確認（飛行前チェック）" }
        }
        div(classes = "card-body") {
            p(classes = "text-muted small") {
                +"航空法とは別の法律（小型無人機等飛行禁止法）の確認項目です。対象施設の周辺で飛行させる前に確認してください。この確認は法令への適合を保証するものではありません。"
                br()
                +"対象施設周辺地域の範囲は、国土地理院の"
                a(href = "https://maps.gsi.go.jp/", target = "_blank") {
                    attributes["rel"] = "noopener"
                    +"地理院地図"
                }
                +"で確認できます（制度の案内は"
                a(href = "https://www.npa.go.jp/bureau/security/kogatamujinki/index.html", target = "_blank") {
                    attributes["rel"] = "noopener"
                    +"警察庁のページ"
                }
                +"をご覧ください）。"
            }
            ProhibitedAreaActCatalog.all.forEach { item ->
                div(classes = "form-check") {
                    val boxId = "prohibited-act-${item.code}"
                    checkBoxInput(classes = "form-check-input") {
                        name = "prohibitedAreaActChecks"
                        value = item.code
                        id = boxId
                        checked = item.code in selectedCodes
                    }
                    label(classes = "form-check-label") {
                        htmlFor = boxId
                        +item.label
                    }
                }
            }
        }
    }
}

fun FlowContent.dailyChecklistFields(record: DailyInspectionRecord?) {
    val values = record?.checklistValues() ?: emptyMap()
    div(classes = "card border-secondary mb-3") {
        div(classes = "card-header d-flex justify-content-between align-items-center") {
            h5(classes = "mb-0") { +"日常点検項目（様式2）" }
            button(classes = "btn btn-sm btn-outline-success", type = kotlinx.html.ButtonType.button) {
                attributes["onclick"] = "document.querySelectorAll('.check-normal').forEach(function(el){ el.checked = true; })"
                +"すべて異常なし"
            }
        }
        div(classes = "card-body p-0") {
            div(classes = "table-responsive") {
                table(classes = "table table-sm mb-0") {
                    thead {
                        tr {
                            th { +"点検項目" }
                            th { +"結果" }
                        }
                    }
                    tbody {
                        DailyInspectionChecklist.items.forEach { item ->
                            tr {
                                td {
                                    +item.label
                                    br()
                                    small(classes = "text-muted") { +item.hint }
                                }
                                td {
                                    div(classes = "form-check form-check-inline") {
                                        val normalId = "${item.field}-normal"
                                        radioInput(classes = "form-check-input check-normal", name = item.field) {
                                            id = normalId
                                            value = DailyInspectionChecklist.NORMAL
                                            checked = values[item.field] == DailyInspectionChecklist.NORMAL
                                        }
                                        label(classes = "form-check-label") {
                                            htmlFor = normalId
                                            +"異常なし"
                                        }
                                    }
                                    div(classes = "form-check form-check-inline") {
                                        val abnormalId = "${item.field}-abnormal"
                                        radioInput(classes = "form-check-input", name = item.field) {
                                            id = abnormalId
                                            value = DailyInspectionChecklist.ABNORMAL
                                            checked = values[item.field] == DailyInspectionChecklist.ABNORMAL
                                        }
                                        label(classes = "form-check-label") {
                                            htmlFor = abnormalId
                                            +"異常あり"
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
