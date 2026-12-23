package utils

import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.html.*
import kotlinx.html.*
import utils.GTMHelper.addGTMBodyScript
import utils.GTMHelper.addGTMHeadScript
import utils.PolicyHelper.addFooter

object ErrorPageHelper {
    
    suspend fun respondWithErrorPage(call: ApplicationCall, statusCode: HttpStatusCode, errorTitle: String, errorMessage: String) {
        call.respondHtml(statusCode) {
            lang = "ja"
            head {
                val fullTitle = if (errorTitle.contains("OpenDroneDiary")) errorTitle else "$errorTitle - OpenDroneDiary"
                title { +fullTitle }
                link(rel = "icon", href = "/favicon.ico", type = "image/x-icon") {
                    attributes["sizes"] = "256x256"
                }
                meta(charset = "utf-8")
                meta(name = "viewport", content = "width=device-width, initial-scale=1")
                
                // SEO meta tags for error pages
                meta(name = "description", content = "ドローンの飛行日誌を管理するためのオープンソースのツールです。")
                meta(name = "robots", content = "noindex, nofollow")
                
                // Open Graph meta tags
                meta {
                    attributes["property"] = "og:title"
                    attributes["content"] = fullTitle
                }
                meta {
                    attributes["property"] = "og:description"
                    attributes["content"] = "ドローンの飛行日誌を管理するためのオープンソースのツールです。"
                }
                meta {
                    attributes["property"] = "og:type"
                    attributes["content"] = "website"
                }
                meta {
                    attributes["property"] = "og:site_name"
                    attributes["content"] = "OpenDroneDiary"
                }
                
                link(rel = "stylesheet", href = "https://cdn.jsdelivr.net/npm/bootstrap@5.3.0/dist/css/bootstrap.min.css")
                script(src = "https://cdn.jsdelivr.net/npm/bootstrap@5.3.0/dist/js/bootstrap.bundle.min.js") { }
                addGTMHeadScript()
            }
            body(classes = "d-flex flex-column min-vh-100") {
                addGTMBodyScript()
                div(classes = "container mt-5") {
                    div(classes = "row justify-content-center") {
                        div(classes = "col-md-8") {
                            div(classes = "card") {
                                div(classes = "card-header") {
                                    h1(classes = "card-title mb-0") { +errorTitle }
                                }
                                div(classes = "card-body") {
                                    div(classes = "alert alert-danger") {
                                        +errorMessage
                                    }
                                    div(classes = "d-grid gap-2") {
                                        a(href = "/", classes = "btn btn-primary") { +"トップページに戻る" }
                                    }
                                    // 主要機能への導線（ログインが必要なページはログイン画面へ誘導される）
                                    div(classes = "d-flex flex-wrap gap-2 mt-3") {
                                        a(href = "/dashboard", classes = "btn btn-outline-secondary btn-sm") { +"ダッシュボード" }
                                        a(href = "/flightlogs/ui", classes = "btn btn-outline-secondary btn-sm") { +"飛行記録" }
                                        a(href = "/dailyinspections/ui", classes = "btn btn-outline-secondary btn-sm") { +"日常点検" }
                                        a(href = "/maintenanceinspections/ui", classes = "btn btn-outline-secondary btn-sm") { +"点検整備" }
                                        a(href = "/aircraft/ui", classes = "btn btn-outline-secondary btn-sm") { +"機体台帳" }
                                        a(href = "/pilots/ui", classes = "btn btn-outline-secondary btn-sm") { +"パイロット管理" }
                                    }
                                }
                            }
                        }
                    }
                }
                addFooter()
            }
        }
    }
    
    suspend fun respondWithSystemError(call: ApplicationCall) {
        respondWithErrorPage(
            call,
            HttpStatusCode.InternalServerError,
            "システムエラー",
            "申し訳ございません。システムエラーが発生しました。しばらく時間をおいてから再度お試しください。"
        )
    }
}