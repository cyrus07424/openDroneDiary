package routing

import io.ktor.server.application.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import io.ktor.server.request.*
import io.ktor.server.sessions.*
import io.ktor.http.*
import com.opendronediary.model.UserSession
import com.opendronediary.service.UserService
import com.opendronediary.service.RegisterResult
import com.opendronediary.service.RegisterField
import com.opendronediary.service.ConfirmRegistrationResult
import com.opendronediary.service.ResetPasswordResult
import com.opendronediary.service.EmailService
import com.opendronediary.service.SlackService
import com.opendronediary.service.CaptchaService
import io.ktor.server.html.respondHtml
import kotlinx.html.*
import utils.GTMHelper.addGTMHeadScript
import utils.GTMHelper.addGTMBodyScript
import utils.PolicyHelper.addFooter
import utils.PolicyHelper.isTermsOfServiceEnabled
import utils.PolicyHelper.getTermsOfServiceUrl
import utils.RequestContextHelper

/**
 * ユーザー登録フォームの再表示に使う状態。
 * 入力値を保持したまま、項目ごとのエラーメッセージを画面に出すために使う。
 */
data class RegisterFormState(
    val username: String = "",
    val email: String = "",
    val agreeToTerms: Boolean = false,
    val fieldErrors: Map<String, String> = emptyMap(),
    val summaryMessage: String? = null,
)

private fun FlowContent.invalidFeedback(message: String?) {
    if (message != null) {
        div(classes = "invalid-feedback d-block") { +message }
    }
}

private fun controlClasses(hasError: Boolean): String =
    if (hasError) "form-control is-invalid" else "form-control"

/**
 * ユーザー登録フォームを描画する。エラーがある場合も同じフォームに戻し、
 * 入力値を保ったまま該当の入力欄にエラーメッセージを表示する。
 */
fun HTML.registerPage(captchaChallengeId: String, state: RegisterFormState) {
    val errors = state.fieldErrors
    val firstErrorField = listOf("username", "email", "password", "captchaAnswer", "agreeToTerms")
        .firstOrNull { errors.containsKey(it) }
    head { bootstrapHead("ユーザー登録", includeSEO = true, noindex = true) }
    body(classes = "d-flex flex-column min-vh-100") {
        addGTMBodyScript()
        div(classes = "container mt-5") {
            div(classes = "row justify-content-center") {
                div(classes = "col-md-6") {
                    div(classes = "card") {
                        div(classes = "card-header") {
                            h1(classes = "card-title mb-0") { +"ユーザー登録" }
                        }
                        div(classes = "card-body") {
                            if (state.summaryMessage != null) {
                                div(classes = "alert alert-danger") {
                                    attributes["role"] = "alert"
                                    +state.summaryMessage
                                }
                            }
                            form(action = "/register", method = FormMethod.post) {
                                attributes["novalidate"] = ""
                                hiddenInput {
                                    name = "captchaChallengeId"
                                    id = "registerCaptchaChallengeId"
                                    value = captchaChallengeId
                                }
                                div(classes = "mb-3") {
                                    label(classes = "form-label") {
                                        htmlFor = "registerUsername"
                                        +"ユーザー名"
                                    }
                                    textInput(classes = controlClasses(errors.containsKey("username"))) {
                                        name = "username"
                                        id = "registerUsername"
                                        value = state.username
                                        placeholder = "ユーザー名を入力してください"
                                        required = true
                                        if (firstErrorField == "username") attributes["autofocus"] = ""
                                    }
                                    invalidFeedback(errors["username"])
                                }
                                div(classes = "mb-3") {
                                    label(classes = "form-label") {
                                        htmlFor = "registerEmail"
                                        +"メールアドレス"
                                    }
                                    emailInput(classes = controlClasses(errors.containsKey("email"))) {
                                        name = "email"
                                        id = "registerEmail"
                                        value = state.email
                                        placeholder = "メールアドレスを入力してください"
                                        required = true
                                        if (firstErrorField == "email") attributes["autofocus"] = ""
                                    }
                                    invalidFeedback(errors["email"])
                                }
                                div(classes = "mb-3") {
                                    label(classes = "form-label") {
                                        htmlFor = "registerPassword"
                                        +"パスワード"
                                    }
                                    passwordInput(classes = controlClasses(errors.containsKey("password"))) {
                                        name = "password"
                                        id = "registerPassword"
                                        placeholder = "パスワードを入力してください"
                                        required = true
                                        if (firstErrorField == "password") attributes["autofocus"] = ""
                                        attributes["onkeyup"] = "checkPasswordStrength('registerPassword', 'passwordStrengthMeter')"
                                    }
                                    invalidFeedback(errors["password"])
                                    // Password strength meter
                                    div(classes = "mt-2") {
                                        div(classes = "password-strength-meter") {
                                            id = "passwordStrengthMeter"
                                            style = "display: none;"
                                            div(classes = "password-strength-bar") {
                                                div(classes = "password-strength-fill") {
                                                    id = "passwordStrengthFill"
                                                }
                                            }
                                            div(classes = "password-strength-text mt-1") {
                                                id = "passwordStrengthText"
                                            }
                                        }
                                    }
                                }

                                div(classes = "mb-3") {
                                    label(classes = "form-label") {
                                        htmlFor = "registerCaptchaAnswer"
                                        +"画像認証"
                                    }
                                    div(classes = "mb-2") {
                                        img(
                                            src = "/register/captcha/$captchaChallengeId",
                                            alt = "CAPTCHA画像",
                                            classes = "img-fluid border rounded"
                                        ) {
                                            id = "registerCaptchaImage"
                                            attributes["style"] = "max-width: 220px;"
                                        }
                                        button(type = ButtonType.button, classes = "btn btn-outline-secondary btn-sm ms-2 align-top") {
                                            id = "registerCaptchaReload"
                                            +"画像を更新"
                                        }
                                    }
                                    textInput(classes = controlClasses(errors.containsKey("captchaAnswer"))) {
                                        name = "captchaAnswer"
                                        id = "registerCaptchaAnswer"
                                        placeholder = "画像に表示された文字を入力してください"
                                        required = true
                                        if (firstErrorField == "captchaAnswer") attributes["autofocus"] = ""
                                        attributes["autocomplete"] = "off"
                                        attributes["autocapitalize"] = "off"
                                        attributes["spellcheck"] = "false"
                                    }
                                    invalidFeedback(errors["captchaAnswer"])
                                    div(classes = "form-text") {
                                        +"画像が読みにくい場合は「画像を更新」ボタンで新しい画像を表示できます。入力内容はそのまま残ります。"
                                    }
                                }

                                // Terms of Service checkbox - only show if URL is configured
                                if (isTermsOfServiceEnabled()) {
                                    div(classes = "mb-3") {
                                        div(classes = "form-check") {
                                            checkBoxInput(
                                                classes = if (errors.containsKey("agreeToTerms")) {
                                                    "form-check-input is-invalid"
                                                } else {
                                                    "form-check-input"
                                                }
                                            ) {
                                                name = "agreeToTerms"
                                                id = "agreeToTerms"
                                                required = true
                                                checked = state.agreeToTerms
                                            }
                                            label(classes = "form-check-label") {
                                                htmlFor = "agreeToTerms"
                                                unsafe {
                                                    raw("""<a href="${getTermsOfServiceUrl()}" target="_blank" class="text-decoration-none">利用規約</a>に同意します""")
                                                }
                                            }
                                            invalidFeedback(errors["agreeToTerms"])
                                        }
                                    }
                                }

                                div(classes = "d-grid") {
                                    submitInput(classes = "btn btn-success") { value = "登録" }
                                }
                            }
                            hr()
                            div(classes = "text-center") {
                                a(href = "/login", classes = "btn btn-link") { +"ログインはこちら" }
                            }
                        }
                    }
                }
            }
        }
        script(type = "text/javascript") {
            unsafe {
                +"""
                document.getElementById('registerCaptchaReload')?.addEventListener('click', async function () {
                    const button = this;
                    button.disabled = true;
                    try {
                        const response = await fetch('/register/new-captcha', { headers: { 'Accept': 'application/json' } });
                        if (!response.ok) return;
                        const data = await response.json();
                        if (!data.challengeId) return;
                        document.getElementById('registerCaptchaChallengeId').value = data.challengeId;
                        document.getElementById('registerCaptchaImage').src = '/register/captcha/' + encodeURIComponent(data.challengeId);
                        const answer = document.getElementById('registerCaptchaAnswer');
                        answer.value = '';
                        answer.focus();
                    } catch (e) {
                        // 取得に失敗した場合は従来どおりページ再読み込みで対応できるため、ここでは何もしない
                    } finally {
                        button.disabled = false;
                    }
                });
                """
            }
        }
        addPasswordStrengthMeter()
        addFormSubmissionModal()
        addFooter()
    }
}

/**
 * ログインフォームの再表示に使う状態。
 */
data class LoginFormState(
    val email: String = "",
    val errorMessage: String? = null,
)

/**
 * ログインフォームを描画する。認証に失敗した場合も同じフォームに戻し、
 * メールアドレスを保持したままエラーメッセージを表示する。
 */
fun HTML.loginPage(state: LoginFormState) {
    val hasError = state.errorMessage != null
    head { bootstrapHead("ログイン", includeSEO = true, noindex = true) }
    body(classes = "d-flex flex-column min-vh-100") {
        addGTMBodyScript()
        div(classes = "container mt-5") {
            div(classes = "row justify-content-center") {
                div(classes = "col-md-6") {
                    div(classes = "card") {
                        div(classes = "card-header") {
                            h1(classes = "card-title mb-0") { +"ログイン" }
                        }
                        div(classes = "card-body") {
                            // 認証エラーは入力欄直下の invalid-feedback に一本化し、バナーは併記しない
                            form(action = "/login", method = FormMethod.post) {
                                div(classes = "mb-3") {
                                    label(classes = "form-label") {
                                        htmlFor = "loginEmail"
                                        +"メールアドレス"
                                    }
                                    emailInput(classes = controlClasses(hasError)) {
                                        name = "email"
                                        id = "loginEmail"
                                        value = state.email
                                        placeholder = "メールアドレスを入力してください"
                                        required = true
                                    }
                                }
                                div(classes = "mb-3") {
                                    label(classes = "form-label") {
                                        htmlFor = "loginPassword"
                                        +"パスワード"
                                    }
                                    passwordInput(classes = controlClasses(hasError)) {
                                        name = "password"
                                        id = "loginPassword"
                                        placeholder = "パスワードを入力してください"
                                        required = true
                                        if (hasError) attributes["autofocus"] = ""
                                    }
                                    if (hasError) {
                                        invalidFeedback(state.errorMessage ?: "メールアドレスとパスワードを確認してください。")
                                    }
                                }
                                div(classes = "d-grid") {
                                    submitInput(classes = "btn btn-primary") { value = "ログイン" }
                                }
                            }
                            hr()
                            div(classes = "text-center") {
                                a(href = "/register", classes = "btn btn-link") { +"ユーザー登録はこちら" }
                                br()
                                a(href = "/forgot-password", classes = "btn btn-link text-muted") { +"パスワードを忘れた場合" }
                            }
                        }
                    }
                }
            }
        }
        addFormSubmissionModal()
        addFooter()
    }
}

// Helper function to add form submission modal dialog and JavaScript
fun BODY.addFormSubmissionModal() {
    // Modal dialog for form submission loading
    div(classes = "modal fade") {
        id = "loadingModal"
        attributes["data-bs-backdrop"] = "static"
        attributes["data-bs-keyboard"] = "false"
        div(classes = "modal-dialog modal-dialog-centered") {
            div(classes = "modal-content") {
                div(classes = "modal-body text-center py-4") {
                    div(classes = "spinner-border text-primary mb-3") {
                        attributes["role"] = "status"
                        span(classes = "visually-hidden") { +"読み込み中..." }
                    }
                    h5(classes = "modal-title") { 
                        id = "loadingModalMessage"
                        +"処理中です..." 
                    }
                    p(classes = "text-muted mb-0") { +"しばらくお待ちください" }
                }
            }
        }
    }
    
    // JavaScript for form submission handling
    script(type = "text/javascript") {
        unsafe {
            +"""
            // Form submission messages mapping
            const FORM_MESSAGES = {
                'create': '登録中です...',
                'update': '更新中です...',
                'delete': '削除中です...',
                'login': 'ログイン中です...',
                'register': '登録中です...',
                'reset': 'メール送信中です...',
                'password-update': 'パスワード更新中です...',
                'default': '処理中です...'
            };
            
            // Function to get appropriate message based on form action and content
            function getFormMessage(form) {
                const action = form.getAttribute('action') || '';
                const submitValue = form.querySelector('input[type="submit"]')?.value || '';
                
                // Check for delete action
                if (form.querySelector('input[name="_method"][value="delete"]') || 
                    submitValue.includes('削除')) {
                    return FORM_MESSAGES.delete;
                }
                
                // Check by submit button text
                if (submitValue.includes('ログイン')) return FORM_MESSAGES.login;
                if (submitValue.includes('登録')) return FORM_MESSAGES.register;
                if (submitValue.includes('更新')) return FORM_MESSAGES.update;
                if (submitValue.includes('追加')) return FORM_MESSAGES.create;
                if (submitValue.includes('リセット') || submitValue.includes('送信')) return FORM_MESSAGES.reset;
                if (submitValue.includes('パスワード')) return FORM_MESSAGES['password-update'];
                
                // Check by URL path
                if (action.includes('/login')) return FORM_MESSAGES.login;
                if (action.includes('/register')) return FORM_MESSAGES.register;
                if (action.includes('/forgot-password')) return FORM_MESSAGES.reset;
                if (action.includes('/reset-password')) return FORM_MESSAGES['password-update'];
                
                // Default for POST to creation endpoints
                if (action && !action.includes('/ui/')) return FORM_MESSAGES.create;
                
                return FORM_MESSAGES.default;
            }
            
            // Add event listeners to all forms when DOM is loaded
            document.addEventListener('DOMContentLoaded', function() {
                const forms = document.querySelectorAll('form');
                const modal = new bootstrap.Modal(document.getElementById('loadingModal'));
                const modalMessage = document.getElementById('loadingModalMessage');
                
                forms.forEach(function(form) {
                    form.addEventListener('submit', function(e) {
                        // Get the submit button that was clicked
                        const submitButton = form.querySelector('input[type="submit"]');
                        
                        // Disabling the submitter inside submit cancels the POST in some browsers.
                        // Defer it so the request body is built first.
                        setTimeout(function() {
                            if (submitButton) {
                                submitButton.disabled = true;
                            }
                        }, 0);
                        
                        // Set appropriate message and show modal
                        try {
                            const message = getFormMessage(form);
                            if (modalMessage) {
                                modalMessage.textContent = message;
                            }
                            if (modal) {
                                modal.show();
                            }
                        } catch (err) {
                            console.error(err);
                        }
                        
                        // Re-enable submit button after a delay in case of errors
                        setTimeout(function() {
                            if (submitButton) {
                                submitButton.disabled = false;
                            }
                        }, 5000);
                    });
                });
            });
            """
        }
    }
}

// Helper function to add password strength meter CSS and JavaScript
fun BODY.addPasswordStrengthMeter() {
    // Add CSS for password strength meter
    style(type = "text/css") {
        unsafe {
            +"""
            .password-strength-bar {
                width: 100%;
                height: 8px;
                background-color: #e0e0e0;
                border-radius: 4px;
                overflow: hidden;
            }
            
            .password-strength-fill {
                height: 100%;
                transition: width 0.3s ease, background-color 0.3s ease;
                width: 0%;
                background-color: #dc3545;
            }
            
            .password-strength-text {
                font-size: 0.875rem;
                font-weight: 500;
            }
            
            .strength-very-weak .password-strength-fill { background-color: #dc3545; width: 20%; }
            .strength-weak .password-strength-fill { background-color: #fd7e14; width: 40%; }
            .strength-fair .password-strength-fill { background-color: #ffc107; width: 60%; }
            .strength-good .password-strength-fill { background-color: #198754; width: 80%; }
            .strength-strong .password-strength-fill { background-color: #0d6efd; width: 100%; }
            
            .text-very-weak { color: #dc3545; }
            .text-weak { color: #fd7e14; }
            .text-fair { color: #ffc107; }
            .text-good { color: #198754; }
            .text-strong { color: #0d6efd; }
            """
        }
    }
    
    // Add JavaScript for password strength checking
    script(type = "text/javascript") {
        unsafe {
            +"""
            function checkPasswordStrength(passwordFieldId, meterContainerId) {
                const password = document.getElementById(passwordFieldId).value;
                const meterContainer = document.getElementById(meterContainerId);
                
                // Determine element IDs based on the meter container
                let strengthFillId, strengthTextId;
                if (meterContainerId === 'passwordStrengthMeter') {
                    strengthFillId = 'passwordStrengthFill';
                    strengthTextId = 'passwordStrengthText';
                } else if (meterContainerId === 'resetPasswordStrengthMeter') {
                    strengthFillId = 'resetPasswordStrengthFill';
                    strengthTextId = 'resetPasswordStrengthText';
                } else {
                    return; // Unknown meter container
                }
                
                const strengthFill = document.getElementById(strengthFillId);
                const strengthText = document.getElementById(strengthTextId);
                
                if (!strengthFill || !strengthText) return;
                
                if (password.length === 0) {
                    meterContainer.style.display = 'none';
                    return;
                }
                
                meterContainer.style.display = 'block';
                
                // Simple client-side strength calculation (basic heuristics)
                let score = 0;
                let feedback = '';
                
                // Length check
                if (password.length >= 8) score += 1;
                if (password.length >= 12) score += 1;
                
                // Character variety checks
                if (/[a-z]/.test(password)) score += 1;
                if (/[A-Z]/.test(password)) score += 1;
                if (/[0-9]/.test(password)) score += 1;
                if (/[^A-Za-z0-9]/.test(password)) score += 1;
                
                // Common patterns penalty
                if (/^(password|123456|qwerty)/i.test(password)) score = Math.max(0, score - 2);
                
                // Remove all previous strength classes
                meterContainer.classList.remove('strength-very-weak', 'strength-weak', 'strength-fair', 'strength-good', 'strength-strong');
                strengthText.classList.remove('text-very-weak', 'text-weak', 'text-fair', 'text-good', 'text-strong');
                
                if (score <= 1) {
                    meterContainer.classList.add('strength-very-weak');
                    strengthText.classList.add('text-very-weak');
                    feedback = '非常に弱いパスワードです';
                } else if (score <= 2) {
                    meterContainer.classList.add('strength-weak');
                    strengthText.classList.add('text-weak');
                    feedback = '弱いパスワードです';
                } else if (score <= 3) {
                    meterContainer.classList.add('strength-fair');
                    strengthText.classList.add('text-fair');
                    feedback = '普通のパスワードです';
                } else if (score <= 4) {
                    meterContainer.classList.add('strength-good');
                    strengthText.classList.add('text-good');
                    feedback = '良いパスワードです';
                } else {
                    meterContainer.classList.add('strength-strong');
                    strengthText.classList.add('text-strong');
                    feedback = '非常に強いパスワードです';
                }
                
                strengthText.textContent = feedback;
            }
            """
        }
    }
}

// Helper function to create Bootstrap head with CDN links and SEO meta tags
fun HEAD.bootstrapHead(pageTitle: String, includeSEO: Boolean = false, noindex: Boolean = false) {
    val fullTitle = if (pageTitle.contains("OpenDroneDiary")) pageTitle else "$pageTitle - OpenDroneDiary"
    title { +fullTitle }
    link(rel = "icon", href = "/favicon.ico", type = "image/x-icon") {
        attributes["sizes"] = "256x256"
    }
    meta(charset = "utf-8")
    meta(name = "viewport", content = "width=device-width, initial-scale=1")
    
    // SEO meta tags for public pages
    if (includeSEO) {
        meta(name = "description", content = "ドローンの飛行日誌を管理するためのオープンソースのツールです。飛行記録、日常点検、整備記録を簡単に管理できます。")
        meta(name = "keywords", content = "ドローン,飛行日誌,飛行記録,点検記録,整備記録,オープンソース,drone,flight log,inspection")
        meta(name = "author", content = "OpenDroneDiary")
        if (noindex) {
            meta(name = "robots", content = "noindex, nofollow")
        } else {
            meta(name = "robots", content = "index, follow")
        }
        
        // Open Graph meta tags for social sharing
        meta {
            attributes["property"] = "og:title"
            attributes["content"] = fullTitle
        }
        meta {
            attributes["property"] = "og:description"
            attributes["content"] = "ドローンの飛行日誌を管理するためのオープンソースのツールです。飛行記録、日常点検、整備記録を簡単に管理できます。"
        }
        meta {
            attributes["property"] = "og:type"
            attributes["content"] = "website"
        }
        meta {
            attributes["property"] = "og:site_name"
            attributes["content"] = "OpenDroneDiary"
        }
        
        // Twitter Card meta tags
        meta(name = "twitter:card", content = "summary")
        meta(name = "twitter:title", content = fullTitle)
        meta(name = "twitter:description", content = "ドローンの飛行日誌を管理するためのオープンソースのツールです。")
    } else {
        // Pages that are not public landing pages (signed-in pages, error pages,
        // confirmation pages) must not be indexed by search engines.
        meta(name = "robots", content = "noindex, nofollow")
    }
    
    link(rel = "stylesheet", href = "https://cdn.jsdelivr.net/npm/bootstrap@5.3.0/dist/css/bootstrap.min.css")
    script(src = "https://cdn.jsdelivr.net/npm/bootstrap@5.3.0/dist/js/bootstrap.bundle.min.js") { }
    style {
        unsafe {
            +"""
            :root {
                color-scheme: light;
                --bs-primary: #24734f;
                --bs-primary-rgb: 36, 115, 79;
                --app-ink: #1e3028;
                --app-muted: #68786f;
                --app-surface: #ffffff;
                --app-canvas: #f3f7f4;
                --app-border: #e1eae4;
            }

            body {
                color: var(--app-ink);
                background:
                    radial-gradient(ellipse at 8% 0%, rgba(210, 233, 216, .48), transparent 32rem),
                    var(--app-canvas);
                font-family: Inter, -apple-system, BlinkMacSystemFont, "Segoe UI", sans-serif;
                line-height: 1.6;
            }

            h1, h2, h3, h4, h5, h6 {
                color: var(--app-ink);
                letter-spacing: -.025em;
            }

            .card {
                border: 1px solid var(--app-border);
                border-radius: 1rem;
                background: var(--app-surface);
                box-shadow: 0 8px 24px rgba(29, 63, 43, .045);
            }

            .card-header {
                padding: 1rem 1.25rem;
                border-bottom-color: var(--app-border);
                border-radius: 1rem 1rem 0 0 !important;
                background: #fbfdfb;
            }

            .card-body {
                padding: 1.25rem;
            }

            .btn {
                border-radius: .65rem;
                font-weight: 600;
                transition: transform .15s ease, box-shadow .15s ease, background-color .15s ease;
            }

            .btn:hover {
                transform: translateY(-1px);
            }

            .btn-primary, .btn-success {
                border-color: #24734f;
                background-color: #24734f;
            }

            .btn-primary:hover, .btn-success:hover {
                border-color: #1d5e40;
                background-color: #1d5e40;
            }

            .form-control, .form-select {
                min-height: 2.75rem;
                border-color: #d6e1d9;
                border-radius: .65rem;
            }

            .form-control:focus, .form-select:focus {
                border-color: #63a47d;
                box-shadow: 0 0 0 .2rem rgba(36, 115, 79, .14);
            }

            .table > :not(caption) > * > * {
                padding: .8rem .75rem;
                border-bottom-color: #e8eee9;
            }

            .table thead th {
                color: #53645a;
                font-size: .82rem;
                font-weight: 700;
                white-space: nowrap;
            }

            .text-muted {
                color: var(--app-muted) !important;
            }

            a:focus-visible, button:focus-visible, input:focus-visible, select:focus-visible, textarea:focus-visible {
                outline: 3px solid rgba(36, 115, 79, .45);
                outline-offset: 2px;
            }

            @media (prefers-reduced-motion: reduce) {
                *, *::before, *::after {
                    scroll-behavior: auto !important;
                    transition-duration: .01ms !important;
                }
            }

            @media (max-width: 575.98px) {
                .card-body {
                    padding: 1rem;
                }

                .container {
                    padding-right: 1rem;
                    padding-left: 1rem;
                }
            }
            """
        }
    }
    addGTMHeadScript()
}

fun Route.configureTopAndAuthRouting(
    userService: UserService,
    emailService: EmailService,
    slackService: SlackService,
    captchaService: CaptchaService
) {
    get("/favicon.ico") {
        call.response.headers.append(HttpHeaders.CacheControl, "public, max-age=86400")
        call.respondBytes(utils.Favicon.iconBytes, utils.Favicon.contentType)
    }
    get("/robots.txt") {
        // Only the public top page should be indexed. Everything else on this
        // host is a sign-in page or a signed-in application page.
        call.respondText(utils.RobotsTxt.content, ContentType.Text.Plain.withCharset(Charsets.UTF_8))
    }
    get("/") {
        val session = call.sessions.get<UserSession>()
        call.respondHtml {
            lang = "ja"
            head { bootstrapHead("トップ", includeSEO = true) }
            body(classes = "d-flex flex-column min-vh-100") {
                addGTMBodyScript()
                div(classes = "container mt-5") {
                    div(classes = "row justify-content-center") {
                        div(classes = "col-md-8") {
                            div(classes = "card overflow-hidden") {
                                div(classes = "card-header px-4 py-4") {
                                    p(classes = "text-success fw-semibold small text-uppercase mb-2") { +"FLIGHT & AIRCRAFT LOGBOOK" }
                                    h1(classes = "card-title h2 mb-2") { +"OpenDroneDiary" }
                                    p(classes = "text-muted mb-0") { +"ドローンの飛行記録・点検・機体情報を、ひとつの場所で管理できます。" }
                                }
                                div(classes = "card-body p-4") {
                                    if (session != null) {
                                        div(classes = "alert alert-success border-0") { +"${session.username} さん、ログイン中です。" }
                                        div(classes = "d-flex flex-wrap gap-2") {
                                            a(href = "/dashboard", classes = "btn btn-primary") { +"ダッシュボードを開く" }
                                            a(href = "/flightlogs/ui", classes = "btn btn-outline-primary") { +"飛行記録" }
                                            a(href = "/dailyinspections/ui", classes = "btn btn-outline-primary") { +"日常点検" }
                                            a(href = "/maintenanceinspections/ui", classes = "btn btn-outline-primary") { +"点検整備" }
                                            a(href = "/aircraft/ui", classes = "btn btn-outline-secondary") { +"機体台帳" }
                                            a(href = "/pilots/ui", classes = "btn btn-outline-secondary") { +"パイロット管理" }
                                        }
                                        div(classes = "mt-3") {
                                            a(href = "/logout", classes = "link-secondary small") { +"ログアウト" }
                                        }
                                    } else {
                                        p(classes = "card-text text-muted mb-4") { +"飛行後の記録から定期点検の確認まで、日々の運航をシンプルに整理しましょう。" }
                                        div(classes = "d-flex flex-wrap gap-2") {
                                            a(href = "/login", classes = "btn btn-primary") { +"ログイン" }
                                            a(href = "/register", classes = "btn btn-outline-primary") { +"ユーザー登録" }
                                        }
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
    
    // User authentication routes
    get("/login") {
        call.respondHtml {
            lang = "ja"
            loginPage(LoginFormState())
        }
    }
    
    post("/login") {
        val params = call.receiveParameters()
        val email = params["email"] ?: ""
        val password = params["password"] ?: ""
        
        val user = userService.loginByEmail(email, password)
        if (user != null) {
            call.sessions.set(UserSession(user.id, user.username))
            
            // Send Slack notification for successful login
            try {
                val userAgent = RequestContextHelper.extractUserAgent(call)
                val ipAddress = RequestContextHelper.extractIpAddress(call)
                slackService.sendNotification(
                    action = "ユーザーログイン",
                    username = user.username,
                    userAgent = userAgent,
                    ipAddress = ipAddress
                )
            } catch (e: Exception) {
                // Log error but don't fail the login process
                call.application.log.error("Failed to send Slack notification for login", e)
            }
            
            call.respondRedirect("/")
        } else {
            call.respondHtml(HttpStatusCode.Unauthorized) {
                lang = "ja"
                loginPage(
                    LoginFormState(
                        email = email,
                        errorMessage = "メールアドレスとパスワードを確認してください。"
                    )
                )
            }
        }
    }
    
    get("/register") {
        val captchaChallenge = captchaService.createChallenge()
        call.respondHtml {
            lang = "ja"
            registerPage(captchaChallenge.id, RegisterFormState())
        }
    }
    
    post("/register") {
        val params = call.receiveParameters()
        val username = params["username"]?.trim() ?: ""
        val password = params["password"] ?: ""
        val email = params["email"]?.trim() ?: ""
        val captchaChallengeId = params["captchaChallengeId"] ?: ""
        val captchaAnswer = params["captchaAnswer"] ?: ""
        val agreeToTerms = params["agreeToTerms"] ?: ""

        // フォームを再表示するときは画像認証を作り直す（同じ問題は再利用できないため）
        suspend fun respondWithErrors(
            status: HttpStatusCode,
            fieldErrors: Map<String, String>,
            summaryMessage: String = "入力内容を確認してください。",
        ) {
            val challenge = captchaService.createChallenge()
            call.respondHtml(status) {
                lang = "ja"
                registerPage(
                    challenge.id,
                    RegisterFormState(
                        username = username,
                        email = email,
                        agreeToTerms = agreeToTerms.isNotBlank(),
                        fieldErrors = fieldErrors,
                        summaryMessage = summaryMessage,
                    )
                )
            }
        }

        val inputErrors = buildMap {
            if (username.isBlank()) put("username", "ユーザー名を入力してください。")
            if (email.isBlank()) {
                put("email", "メールアドレスを入力してください。")
            } else if (!email.contains("@") || email.startsWith("@") || email.endsWith("@")) {
                put("email", "メールアドレスの形式が正しくありません。")
            }
            if (password.isBlank()) put("password", "パスワードを入力してください。")
        }
        if (inputErrors.isNotEmpty()) {
            respondWithErrors(HttpStatusCode.BadRequest, inputErrors)
            return@post
        }

        if (!captchaService.verifyChallenge(captchaChallengeId, captchaAnswer)) {
            respondWithErrors(
                HttpStatusCode.BadRequest,
                mapOf("captchaAnswer" to "画像認証に失敗しました。新しい画像の文字を入力してください。")
            )
            return@post
        }

        // Check terms of service agreement if enabled
        if (isTermsOfServiceEnabled() && agreeToTerms.isBlank()) {
            respondWithErrors(
                HttpStatusCode.BadRequest,
                mapOf("agreeToTerms" to "利用規約への同意は必須です。")
            )
            return@post
        }
        val result = userService.register(username, password, email)
        when (result) {
            is RegisterResult.PendingVerification -> {
                val emailConfigured = emailService.isConfigured()
                emailService.sendRegistrationVerificationEmail(email, username, result.token)
                
                // Send Slack notification for provisional registration
                try {
                    val userAgent = RequestContextHelper.extractUserAgent(call)
                    val ipAddress = RequestContextHelper.extractIpAddress(call)
                    slackService.sendNotification(
                        action = "仮登録",
                        username = username,
                        userAgent = userAgent,
                        ipAddress = ipAddress,
                        additionalInfo = "メールアドレス: $email"
                    )
                } catch (e: Exception) {
                    // Log error but don't fail the registration process
                    call.application.log.error("Failed to send Slack notification for provisional registration", e)
                }
                
                call.respondHtml {
                    lang = "ja"
                    head { bootstrapHead(if (emailConfigured) "確認メール送信完了" else "仮登録完了") }
                    body(classes = "d-flex flex-column min-vh-100") {
                        addGTMBodyScript()
                        div(classes = "container mt-5") {
                            div(classes = "row justify-content-center") {
                                div(classes = "col-md-6") {
                                    div(classes = "card") {
                                        div(classes = "card-header") {
                                            h1(classes = "card-title mb-0") { +(if (emailConfigured) "確認メール送信完了" else "仮登録完了") }
                                        }
                                        div(classes = "card-body") {
                                            div(classes = "alert alert-success") {
                                                if (emailConfigured) {
                                                    +"確認メールを ${result.email} に送信しました。メール内のリンクをクリックして登録を完了してください。"
                                                } else {
                                                    +"メール送信の設定がないため、確認メールは送っていません。下のリンクから登録を完了してください。"
                                                }
                                            }
                                            if (emailConfigured) {
                                                p { +"メールが届かない場合は、迷惑メールフォルダを確認してください。" }
                                            } else {
                                                p {
                                                    a(href = "/verify-email?token=${result.token}") { +"登録を完了する" }
                                                }
                                            }
                                            a(href = "/login", classes = "btn btn-primary") { +"ログイン画面へ" }
                                        }
                                    }
                                }
                            }
                        }
                        addFooter()
                    }
                }
            }
            is RegisterResult.Failure -> {
                val field = when (result.field) {
                    RegisterField.USERNAME -> "username"
                    RegisterField.EMAIL -> "email"
                    null -> null
                }
                if (field != null) {
                    respondWithErrors(HttpStatusCode.Conflict, mapOf(field to result.message))
                } else {
                    respondWithErrors(HttpStatusCode.Conflict, emptyMap(), result.message)
                }
            }
            is RegisterResult.WeakPassword -> {
                val detail = buildString {
                    append(result.validation.feedback)
                    if (result.validation.suggestions.isNotEmpty()) {
                        append(" 推奨：${result.validation.suggestions}")
                    }
                    if (result.validation.warning.isNotEmpty()) {
                        append(" 警告：${result.validation.warning}")
                    }
                }
                respondWithErrors(
                    HttpStatusCode.BadRequest,
                    mapOf("password" to detail),
                    "パスワードの強度が足りません。"
                )
            }
        }
    }

    get("/register/new-captcha") {
        val challenge = captchaService.createChallenge()
        call.response.header(HttpHeaders.CacheControl, "no-store, no-cache, must-revalidate")
        call.respondText(
            """{"challengeId":"${challenge.id}"}""",
            ContentType.Application.Json
        )
    }

    get("/register/captcha/{challengeId}") {
        val challengeId = call.parameters["challengeId"] ?: ""
        val imageBytes = captchaService.renderChallenge(challengeId)
            ?: return@get call.respond(HttpStatusCode.NotFound)

        call.response.header(HttpHeaders.CacheControl, "no-store, no-cache, must-revalidate")
        call.respondBytes(imageBytes, ContentType.Image.PNG)
    }
    
    get("/verify-email") {
        val token = call.request.queryParameters["token"] ?: ""
        
        if (token.isBlank()) {
            call.respondRedirect("/register")
            return@get
        }
        
        val result = userService.confirmRegistration(token)
        when (result) {
            is ConfirmRegistrationResult.Success -> {
                val user = result.user
                // Send welcome email
                emailService.sendWelcomeEmail(user.email, user.username)
                
                // Send Slack notification for completed registration
                try {
                    val userAgent = RequestContextHelper.extractUserAgent(call)
                    val ipAddress = RequestContextHelper.extractIpAddress(call)
                    slackService.sendNotification(
                        action = "新規ユーザー登録完了",
                        username = user.username,
                        userAgent = userAgent,
                        ipAddress = ipAddress,
                        additionalInfo = "メールアドレス: ${user.email}"
                    )
                } catch (e: Exception) {
                    call.application.log.error("Failed to send Slack notification for registration completion", e)
                }
                
                call.sessions.set(UserSession(user.id, user.username))
                call.respondRedirect("/")
            }
            is ConfirmRegistrationResult.InvalidToken -> {
                call.respondHtml(HttpStatusCode.BadRequest) {
                    lang = "ja"
                    head { bootstrapHead("認証エラー") }
                    body(classes = "d-flex flex-column min-vh-100") {
                        addGTMBodyScript()
                        div(classes = "container mt-5") {
                            div(classes = "row justify-content-center") {
                                div(classes = "col-md-6") {
                                    div(classes = "card") {
                                        div(classes = "card-header") {
                                            h1(classes = "card-title mb-0") { +"認証エラー" }
                                        }
                                        div(classes = "card-body") {
                                            div(classes = "alert alert-danger") {
                                                +"確認リンクが無効または期限切れです。再度ユーザー登録を行ってください。"
                                            }
                                            a(href = "/register", classes = "btn btn-primary") { +"ユーザー登録へ" }
                                        }
                                    }
                                }
                            }
                        }
                        addFooter()
                    }
                }
            }
            is ConfirmRegistrationResult.Failure -> {
                call.respondHtml(HttpStatusCode.Conflict) {
                    lang = "ja"
                    head { bootstrapHead("登録エラー") }
                    body(classes = "d-flex flex-column min-vh-100") {
                        addGTMBodyScript()
                        div(classes = "container mt-5") {
                            div(classes = "row justify-content-center") {
                                div(classes = "col-md-6") {
                                    div(classes = "card") {
                                        div(classes = "card-header") {
                                            h1(classes = "card-title mb-0") { +"登録エラー" }
                                        }
                                        div(classes = "card-body") {
                                            div(classes = "alert alert-danger") {
                                                +result.message
                                            }
                                            a(href = "/register", classes = "btn btn-primary") { +"ユーザー登録へ" }
                                        }
                                    }
                                }
                            }
                        }
                        addFooter()
                    }
                }
            }
        }
    }
    
    get("/logout") {
        call.sessions.clear<UserSession>()
        call.respondRedirect("/")
    }
    
    // Password reset routes
    get("/forgot-password") {
        call.respondHtml {
            lang = "ja"
            head { bootstrapHead("パスワードリセット", includeSEO = true, noindex = true) }
            body(classes = "d-flex flex-column min-vh-100") {
                addGTMBodyScript()
                div(classes = "container mt-5") {
                    div(classes = "row justify-content-center") {
                        div(classes = "col-md-6") {
                            div(classes = "card") {
                                div(classes = "card-header") {
                                    h1(classes = "card-title mb-0") { +"パスワードリセット" }
                                }
                                div(classes = "card-body") {
                                    p { +"パスワードをリセットするには、登録済みのメールアドレスを入力してください。" }
                                    form(action = "/forgot-password", method = FormMethod.post) {
                                        div(classes = "mb-3") {
                                            label(classes = "form-label") { +"メールアドレス" }
                                            emailInput(classes = "form-control") { 
                                                name = "email"
                                                placeholder = "メールアドレスを入力してください"
                                                required = true
                                            }
                                        }
                                        div(classes = "d-grid") {
                                            submitInput(classes = "btn btn-warning") { value = "リセットメールを送信" }
                                        }
                                    }
                                    hr()
                                    div(classes = "text-center") {
                                        a(href = "/login", classes = "btn btn-link") { +"ログイン画面に戻る" }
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
    
    post("/forgot-password") {
        val params = call.receiveParameters()
        val email = params["email"] ?: ""
        
        if (email.isBlank()) {
            call.respondHtml(HttpStatusCode.BadRequest) {
                lang = "ja"
                head { bootstrapHead("エラー") }
                body(classes = "d-flex flex-column min-vh-100") {
                    addGTMBodyScript()
                    div(classes = "container mt-5") {
                        div(classes = "row justify-content-center") {
                            div(classes = "col-md-6") {
                                div(classes = "card") {
                                    div(classes = "card-header") {
                                        h1(classes = "card-title mb-0") { +"入力エラー" }
                                    }
                                    div(classes = "card-body") {
                                        div(classes = "alert alert-danger") {
                                            +"メールアドレスは必須です。"
                                        }
                                        a(href = "/forgot-password", classes = "btn btn-primary") { +"戻る" }
                                    }
                                }
                            }
                        }
                    }
                    addFooter()
                }
            }
            return@post
        }
        
        // Always show success message for security (don't reveal if email exists)
        val token = userService.requestPasswordReset(email)
        if (token != null) {
            emailService.sendPasswordResetEmail(email, token)
        }
        
        call.respondHtml {
            lang = "ja"
            head { bootstrapHead("メール送信完了") }
            body(classes = "d-flex flex-column min-vh-100") {
                addGTMBodyScript()
                div(classes = "container mt-5") {
                    div(classes = "row justify-content-center") {
                        div(classes = "col-md-6") {
                            div(classes = "card") {
                                div(classes = "card-header") {
                                    h1(classes = "card-title mb-0") { +"メール送信完了" }
                                }
                                div(classes = "card-body") {
                                    div(classes = "alert alert-success") {
                                        +"パスワードリセット用のメールを送信しました。メールを確認してください。"
                                    }
                                    p { +"メールが届かない場合は、迷惑メールフォルダを確認してください。" }
                                    a(href = "/login", classes = "btn btn-primary") { +"ログイン画面へ" }
                                }
                            }
                        }
                    }
                }
                addFooter()
            }
        }
    }
    
    get("/reset-password") {
        val token = call.request.queryParameters["token"] ?: ""
        
        if (token.isBlank()) {
            call.respondRedirect("/login")
            return@get
        }
        
        call.respondHtml {
            lang = "ja"
            head { bootstrapHead("新しいパスワード", includeSEO = true, noindex = true) }
            body(classes = "d-flex flex-column min-vh-100") {
                addGTMBodyScript()
                div(classes = "container mt-5") {
                    div(classes = "row justify-content-center") {
                        div(classes = "col-md-6") {
                            div(classes = "card") {
                                div(classes = "card-header") {
                                    h1(classes = "card-title mb-0") { +"新しいパスワードの設定" }
                                }
                                div(classes = "card-body") {
                                    form(action = "/reset-password", method = FormMethod.post) {
                                        hiddenInput {
                                            name = "token"
                                            value = token
                                        }
                                        div(classes = "mb-3") {
                                            label(classes = "form-label") { +"新しいパスワード" }
                                            passwordInput(classes = "form-control") { 
                                                name = "password"
                                                id = "resetPassword"
                                                placeholder = "新しいパスワードを入力してください"
                                                required = true
                                                minLength = "6"
                                                attributes["onkeyup"] = "checkPasswordStrength('resetPassword', 'resetPasswordStrengthMeter')"
                                            }
                                            // Password strength meter
                                            div(classes = "mt-2") {
                                                div(classes = "password-strength-meter") {
                                                    id = "resetPasswordStrengthMeter"
                                                    style = "display: none;"
                                                    div(classes = "password-strength-bar") {
                                                        div(classes = "password-strength-fill") {
                                                            id = "resetPasswordStrengthFill"
                                                        }
                                                    }
                                                    div(classes = "password-strength-text mt-1") {
                                                        id = "resetPasswordStrengthText"
                                                    }
                                                }
                                            }
                                        }
                                        div(classes = "mb-3") {
                                            label(classes = "form-label") { +"パスワード確認" }
                                            passwordInput(classes = "form-control") { 
                                                name = "confirmPassword"
                                                placeholder = "パスワードを再度入力してください"
                                                required = true
                                                minLength = "6"
                                            }
                                        }
                                        div(classes = "d-grid") {
                                            submitInput(classes = "btn btn-success") { value = "パスワードを更新" }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                addPasswordStrengthMeter()
                addFooter()
            }
        }
    }
    
    post("/reset-password") {
        val params = call.receiveParameters()
        val token = params["token"] ?: ""
        val password = params["password"] ?: ""
        val confirmPassword = params["confirmPassword"] ?: ""
        
        if (token.isBlank() || password.isBlank() || confirmPassword.isBlank()) {
            call.respondHtml(HttpStatusCode.BadRequest) {
                lang = "ja"
                head { bootstrapHead("エラー") }
                body(classes = "d-flex flex-column min-vh-100") {
                    addGTMBodyScript()
                    div(classes = "container mt-5") {
                        div(classes = "row justify-content-center") {
                            div(classes = "col-md-6") {
                                div(classes = "card") {
                                    div(classes = "card-header") {
                                        h1(classes = "card-title mb-0") { +"入力エラー" }
                                    }
                                    div(classes = "card-body") {
                                        div(classes = "alert alert-danger") {
                                            +"すべての項目は必須です。"
                                        }
                                        a(href = "/reset-password?token=$token", classes = "btn btn-primary") { +"戻る" }
                                    }
                                }
                            }
                        }
                    }
                    addFooter()
                }
            }
            return@post
        }
        
        if (password != confirmPassword) {
            call.respondHtml(HttpStatusCode.BadRequest) {
                lang = "ja"
                head { bootstrapHead("エラー") }
                body(classes = "d-flex flex-column min-vh-100") {
                    addGTMBodyScript()
                    div(classes = "container mt-5") {
                        div(classes = "row justify-content-center") {
                            div(classes = "col-md-6") {
                                div(classes = "card") {
                                    div(classes = "card-header") {
                                        h1(classes = "card-title mb-0") { +"パスワード不一致" }
                                    }
                                    div(classes = "card-body") {
                                        div(classes = "alert alert-danger") {
                                            +"パスワードが一致しません。"
                                        }
                                        a(href = "/reset-password?token=$token", classes = "btn btn-primary") { +"戻る" }
                                    }
                                }
                            }
                        }
                    }
                    addFooter()
                }
            }
            return@post
        }
        
        val result = userService.resetPassword(token, password)
        when (result) {
            is ResetPasswordResult.Success -> {
                call.respondHtml {
                    lang = "ja"
                    head { bootstrapHead("パスワード更新完了") }
                    body(classes = "d-flex flex-column min-vh-100") {
                        addGTMBodyScript()
                        div(classes = "container mt-5") {
                            div(classes = "row justify-content-center") {
                                div(classes = "col-md-6") {
                                    div(classes = "card") {
                                        div(classes = "card-header") {
                                            h1(classes = "card-title mb-0") { +"パスワード更新完了" }
                                        }
                                        div(classes = "card-body") {
                                            div(classes = "alert alert-success") {
                                                +"パスワードが正常に更新されました。"
                                            }
                                            a(href = "/login", classes = "btn btn-primary") { +"ログインする" }
                                        }
                                    }
                                }
                            }
                        }
                        addFooter()
                    }
                }
            }
            is ResetPasswordResult.InvalidToken -> {
                call.respondHtml(HttpStatusCode.BadRequest) {
                    lang = "ja"
                    head { bootstrapHead("エラー") }
                    body(classes = "d-flex flex-column min-vh-100") {
                        addGTMBodyScript()
                        div(classes = "container mt-5") {
                            div(classes = "row justify-content-center") {
                                div(classes = "col-md-6") {
                                    div(classes = "card") {
                                        div(classes = "card-header") {
                                            h1(classes = "card-title mb-0") { +"トークンエラー" }
                                        }
                                        div(classes = "card-body") {
                                            div(classes = "alert alert-danger") {
                                                +"無効なトークンまたは期限が切れています。"
                                            }
                                            a(href = "/forgot-password", classes = "btn btn-primary") { +"新しくリセットを申請" }
                                        }
                                    }
                                }
                            }
                        }
                        addFooter()
                    }
                }
            }
            is ResetPasswordResult.Failure -> {
                call.respondHtml(HttpStatusCode.InternalServerError) {
                    lang = "ja"
                    head { bootstrapHead("エラー") }
                    body(classes = "d-flex flex-column min-vh-100") {
                        addGTMBodyScript()
                        div(classes = "container mt-5") {
                            div(classes = "row justify-content-center") {
                                div(classes = "col-md-6") {
                                    div(classes = "card") {
                                        div(classes = "card-header") {
                                            h1(classes = "card-title mb-0") { +"システムエラー" }
                                        }
                                        div(classes = "card-body") {
                                            div(classes = "alert alert-danger") {
                                                +"パスワードの更新に失敗しました。しばらく待ってから再試行してください。"
                                            }
                                            a(href = "/reset-password?token=$token", classes = "btn btn-primary") { +"戻る" }
                                        }
                                    }
                                }
                            }
                        }
                        addFooter()
                    }
                }
            }
            is ResetPasswordResult.WeakPassword -> {
                call.respondHtml(HttpStatusCode.BadRequest) {
                    lang = "ja"
                    head { bootstrapHead("パスワード強度エラー") }
                    body(classes = "d-flex flex-column min-vh-100") {
                        addGTMBodyScript()
                        div(classes = "container mt-5") {
                            div(classes = "row justify-content-center") {
                                div(classes = "col-md-6") {
                                    div(classes = "card") {
                                        div(classes = "card-header") {
                                            h1(classes = "card-title mb-0") { +"パスワード強度不足" }
                                        }
                                        div(classes = "card-body") {
                                            div(classes = "alert alert-warning") {
                                                strong { +result.validation.feedback }
                                                if (result.validation.suggestions.isNotEmpty()) {
                                                    br()
                                                    +"推奨：${result.validation.suggestions}"
                                                }
                                                if (result.validation.warning.isNotEmpty()) {
                                                    br()
                                                    +"警告：${result.validation.warning}"
                                                }
                                            }
                                            a(href = "/reset-password?token=$token", classes = "btn btn-primary") { +"戻る" }
                                        }
                                    }
                                }
                            }
                        }
                        addFooter()
                    }
                }
            }
        }
    }
}
