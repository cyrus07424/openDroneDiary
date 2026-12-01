package routing

import kotlinx.html.FlowContent
import kotlinx.html.span

fun FlowContent.requiredBadge() {
    span(classes = "badge bg-danger ms-1") { +"必須" }
}
