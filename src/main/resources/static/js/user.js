const EMAIL_REGEX = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;
const USERNAME_REGEX = /^(?=.*[A-Za-z])(?=.*\d)[A-Za-z\d]{4,}$/;
const HANGUL_JAMO_REGEX = /[\u3131-\u318E\u1100-\u11FF]/;
const MAX_NICKNAME_UNITS = 16;

function getNicknameUnits(value) {
    let units = 0;
    for (const ch of value) {
        units += ch.codePointAt(0) <= 0x7F ? 1 : 2;
    }
    return units;
}

let index = {
    usernameAvailable: null,
    usernameCheckTimer: null,
    signupEmailVerified: false,
    resetEmailVerified: false,
    updateEmailVerified: false,

    init: function() {
        $("#btn-save").on("click", ()=> {
            this.save();
        });

        $("#btn-email-send").on("click", () => {
            this.sendVerificationEmail("SIGNUP");
        });

        $("#btn-email-verify").on("click", () => {
            this.verifyEmailCode("SIGNUP");
        });

        $("#btn-reset-email-send").on("click", () => {
            this.sendVerificationEmail("RESET_PASSWORD");
        });

        $("#btn-reset-email-verify").on("click", () => {
            this.verifyEmailCode("RESET_PASSWORD");
        });

        $("#btn-update-email-send").on("click", () => {
            this.sendVerificationEmail("CHANGE_EMAIL");
        });

        $("#btn-update-email-verify").on("click", () => {
            this.verifyEmailCode("CHANGE_EMAIL");
        });

        $("#btn-reset-password").on("click", () => {
            this.resetPassword();
        });

        $("#btn-update").on("click", ()=> {
            this.update();
        });

        $("#btn-password-change").on("click", () => {
            this.changePassword();
        });

        $("#btn-withdraw").on("click", () => {
            this.withdraw();
        });

        // 회원가입·회원수정 입력 시 실시간 검증 피드백
        if ($("#btn-save").length > 0) {
            $("#username").on("input", () => {
                clearTimeout(this.usernameCheckTimer);
                this.usernameAvailable = null;
                if (this.validateUsername()) {
                    this.usernameCheckTimer = setTimeout(() => this.checkUsernameDuplicate(), 300);
                }
            });
            $("#username").on("blur", () => {
                clearTimeout(this.usernameCheckTimer);
                if (this.validateUsername() && this.usernameAvailable === null) {
                    this.checkUsernameDuplicate();
                }
            });
            $("#password").on("input", () => {
                this.validatePassword();
                if ($("#password-confirm").val()) {
                    this.validatePasswordConfirm();
                }
            });
            $("#password-confirm").on("input", () => this.validatePasswordConfirm());
            $("#email").on("input", () => {
                this.signupEmailVerified = false;
                $("#email-verify-group").addClass("d-none");
                $("#email-code").val("");
                $("#email-verify-status").addClass("d-none").text("");
                this.validateEmail();
            });
            $("#nickname").on("input", () => this.validateNickname(false));
            $("#privacy-consent").on("change", () => this.validatePrivacyConsent());
        }
        if ($("#btn-reset-password").length > 0) {
            $("#reset-email").on("input", () => {
                this.resetEmailVerified = false;
                $("#reset-verify-status").addClass("d-none").text("");
            });
        }
        if ($("#btn-update").length > 0) {
            $("#nickname").on("input", () => this.validateNickname(true));
            $("#email").on("input", () => {
                this.updateEmailVerified = false;
                $("#update-email-verify-group").addClass("d-none");
                $("#update-email-code").val("");
                $("#update-email-verify-status").addClass("d-none").text("");
                if (this.isUpdateEmailChanged()) {
                    $("#btn-update-email-send").removeClass("d-none");
                    this.validateEmail();
                } else {
                    $("#btn-update-email-send").addClass("d-none");
                    $("#email-warning").addClass("d-none");
                }
            });
        }
    },

    validateUsername: function() {
        let username = ($("#username").val() || "").trim();
        let $err = $("#username-error");
        if (!username) {
            $err.removeClass("d-none text-success").addClass("text-danger").text("아이디를 입력해주세요.");
            return false;
        }
        if (username.length < 4) {
            $err.removeClass("d-none text-success").addClass("text-danger").text("아이디는 4자 이상 입력해주세요.");
            return false;
        }
        if (!USERNAME_REGEX.test(username)) {
            $err.removeClass("d-none text-success").addClass("text-danger")
                .text("아이디는 영문과 숫자를 조합해서 입력해주세요. (한글·특수문자 불가)");
            return false;
        }
        $err.removeClass("text-success").addClass("d-none text-danger").text("");
        return true;
    },

    checkUsernameDuplicate: function() {
        let username = ($("#username").val() || "").trim();
        if (!USERNAME_REGEX.test(username)) {
            return;
        }
        $.ajax({
            type: "GET",
            url: "/api/auth/check-username",
            data: { username: username },
            dataType: "json"
        }).done((resp) => {
            // 응답 도착 시점에 사용자가 입력값을 이미 바꿨다면 이전 응답 무시
            if (($("#username").val() || "").trim() !== username) {
                return;
            }
            let result = (resp && resp.data) ? resp.data : null;
            let $err = $("#username-error");
            if (result && result.available) {
                this.usernameAvailable = true;
                $err.removeClass("d-none text-danger").addClass("text-success")
                    .text(result.message || "사용 가능한 아이디입니다.");
            } else {
                this.usernameAvailable = false;
                $err.removeClass("d-none text-success").addClass("text-danger")
                    .text((result && result.message) ? result.message : "이미 존재하는 아이디입니다. 다른 아이디를 입력해주세요.");
            }
        });
    },

    isUpdateEmailChanged: function() {
        let original = ($("#email").attr("data-original-email") || "").trim().toLowerCase();
        let current = ($("#email").val() || "").trim().toLowerCase();
        return current !== original;
    },

    validatePassword: function() {
        let password = $("#password").val() || "";
        let $err = $("#password-error");
        if (!password.trim()) {
            $err.text("비밀번호를 입력해주세요.").removeClass("d-none");
            return false;
        }
        if (password.length < 8) {
            $err.text("비밀번호는 8자 이상 입력해주세요.").removeClass("d-none");
            return false;
        }
        if (password.length > 60) {
            $err.text("비밀번호는 60자 이하로 입력해주세요.").removeClass("d-none");
            return false;
        }
        $err.addClass("d-none").text("");
        return true;
    },

    validatePasswordConfirm: function() {
        let password = $("#password").val() || "";
        let confirm = $("#password-confirm").val() || "";
        let $err = $("#password-confirm-error");
        if (!confirm.trim()) {
            $err.text("비밀번호 확인을 입력해주세요.").removeClass("d-none");
            return false;
        }
        if (password !== confirm) {
            $err.text("비밀번호가 일치하지 않습니다.").removeClass("d-none");
            return false;
        }
        $err.addClass("d-none").text("");
        return true;
    },

    validateEmail: function() {
        let email = ($("#email").val() || "").trim();
        let $warn = $("#email-warning");
        if (!email) {
            $warn.text("이메일을 입력해주세요.").removeClass("d-none");
            return false;
        }
        if (!EMAIL_REGEX.test(email)) {
            $warn.text("형식에 맞지 않습니다").removeClass("d-none");
            return false;
        }
        $warn.addClass("d-none");
        return true;
    },

    getEmailFlowConfig: function(purpose) {
        if (purpose === "RESET_PASSWORD") {
            return {
                emailSel: "#reset-email",
                codeSel: "#reset-code",
                btnSel: "#btn-reset-email-send",
                statusSel: "#reset-verify-status",
                groupSel: null,
                idleLabel: "인증번호 발송",
                busyLabel: "발송 중...",
                flag: "resetEmailVerified",
                isReset: true
            };
        }
        if (purpose === "CHANGE_EMAIL") {
            return {
                emailSel: "#email",
                codeSel: "#update-email-code",
                btnSel: "#btn-update-email-send",
                statusSel: "#update-email-verify-status",
                groupSel: "#update-email-verify-group",
                idleLabel: "이메일 확인",
                busyLabel: "확인 중...",
                flag: "updateEmailVerified",
                isReset: false
            };
        }
        return {
            emailSel: "#email",
            codeSel: "#email-code",
            btnSel: "#btn-email-send",
            statusSel: "#email-verify-status",
            groupSel: "#email-verify-group",
            idleLabel: "이메일 확인",
            busyLabel: "확인 중...",
            flag: "signupEmailVerified",
            isReset: false
        };
    },

    sendVerificationEmail: function(purpose) {
        let cfg = this.getEmailFlowConfig(purpose);
        let email = ($(cfg.emailSel).val() || "").trim();
        let username = cfg.isReset ? ($("#reset-username").val() || "").trim() : null;
        let $btn = $(cfg.btnSel);
        let $status = $(cfg.statusSel);

        if (cfg.isReset && !username) {
            alert("아이디를 먼저 입력해주세요.");
            return;
        }
        if (!email || !EMAIL_REGEX.test(email)) {
            alert("올바른 이메일 주소를 입력해주세요.");
            return;
        }

        $btn.prop("disabled", true).text(cfg.busyLabel);
        $.ajax({
            type: "POST",
            url: "/api/auth/email/send",
            data: JSON.stringify({ email: email, purpose: purpose, username: username }),
            contentType: "application/json; charset=utf-8",
            dataType: "json"
        }).done((resp) => {
            this[cfg.flag] = false;
            if (cfg.groupSel) {
                // 중복 체크 통과 + 인증번호 발송 성공 시에만 인증번호 입력 영역 노출
                $(cfg.groupSel).removeClass("d-none");
                $(cfg.codeSel).focus();
            }
            $status.removeClass("d-none text-danger text-success").addClass("text-primary")
                .text((resp && resp.data) ? resp.data : "인증번호가 발송되었습니다.");
        }).fail((xhr) => {
            let msg = (xhr.responseJSON && xhr.responseJSON.data) ? xhr.responseJSON.data : "인증번호 발송에 실패했습니다.";
            $status.removeClass("d-none text-primary text-success").addClass("text-danger").text(msg);
        }).always(() => {
            $btn.prop("disabled", false).text(cfg.idleLabel);
        });
    },

    verifyEmailCode: function(purpose) {
        let cfg = this.getEmailFlowConfig(purpose);
        let email = ($(cfg.emailSel).val() || "").trim();
        let code = ($(cfg.codeSel).val() || "").trim();
        let $status = $(cfg.statusSel);

        if (!email || !EMAIL_REGEX.test(email)) {
            alert("올바른 이메일 주소를 입력해주세요.");
            return;
        }
        if (!code) {
            $status.removeClass("d-none text-primary text-success").addClass("text-danger").text("인증번호를 입력해주세요.");
            return;
        }

        $.ajax({
            type: "POST",
            url: "/api/auth/email/verify",
            data: JSON.stringify({ email: email, purpose: purpose, code: code }),
            contentType: "application/json; charset=utf-8",
            dataType: "json"
        }).done((resp) => {
            this[cfg.flag] = true;
            $status.removeClass("d-none text-primary text-danger").addClass("text-success")
                .text((resp && resp.data) ? resp.data : "이메일 인증이 완료되었습니다.");
        }).fail((xhr) => {
            this[cfg.flag] = false;
            let msg = (xhr.responseJSON && xhr.responseJSON.data) ? xhr.responseJSON.data : "인증번호 확인에 실패했습니다.";
            $status.removeClass("d-none text-primary text-success").addClass("text-danger").text(msg);
        });
    },

    resetPassword: function() {
        let username = ($("#reset-username").val() || "").trim();
        let email = ($("#reset-email").val() || "").trim();
        let code = ($("#reset-code").val() || "").trim();
        let newPassword = $("#reset-new-password").val() || "";
        let confirmPassword = $("#reset-confirm-password").val() || "";

        if (!username) {
            alert("아이디를 입력해주세요.");
            return;
        }
        if (!this.resetEmailVerified || !code) {
            alert("이메일 인증 확인을 먼저 완료해주세요.");
            return;
        }
        if (newPassword.length < 8) {
            alert("새 비밀번호는 8자 이상 입력해주세요.");
            return;
        }
        if (newPassword !== confirmPassword) {
            alert("새 비밀번호가 일치하지 않습니다.");
            return;
        }

        $.ajax({
            type: "POST",
            url: "/api/auth/password/reset",
            data: JSON.stringify({
                username: username,
                email: email,
                code: code,
                newPassword: newPassword,
                confirmPassword: confirmPassword
            }),
            contentType: "application/json; charset=utf-8",
            dataType: "json"
        }).done((resp) => {
            alert((resp && resp.data) ? resp.data : "비밀번호가 변경되었습니다.");
            location.href = "/auth/loginForm";
        }).fail((xhr) => {
            let msg = (xhr.responseJSON && xhr.responseJSON.data) ? xhr.responseJSON.data : "비밀번호 재설정에 실패했습니다.";
            alert(msg);
        });
    },

    validateNickname: function(isUpdate) {
        let nickname = ($("#nickname").val() || "").trim();
        let $err = $("#nickname-error");
        if (!nickname) {
            if (!isUpdate) {
                let username = ($("#username").val() || "").trim();
                if (username && getNicknameUnits(username) > MAX_NICKNAME_UNITS) {
                    $err.text("닉네임 미입력 시 아이디가 사용됩니다. 한글 8자, 영문 16자 이하 닉네임을 입력해주세요.").removeClass("d-none");
                    return false;
                }
            }
            $err.addClass("d-none").text("");
            return true;
        }
        if (HANGUL_JAMO_REGEX.test(nickname)) {
            $err.text("닉네임에는 한글 초성·모음(ㄱ~ㅎ, ㅏ~ㅣ)을 사용할 수 없습니다.").removeClass("d-none");
            return false;
        }
        if (getNicknameUnits(nickname) > MAX_NICKNAME_UNITS) {
            $err.text("닉네임은 한글 8자, 영문 16자 이하로 입력해주세요.").removeClass("d-none");
            return false;
        }
        $err.addClass("d-none").text("");
        return true;
    },

    validatePrivacyConsent: function() {
        let checked = $("#privacy-consent").is(":checked");
        let $err = $("#privacy-consent-error");
        if (!checked) {
            $err.text("개인정보 수집·이용에 동의해주세요.").removeClass("d-none");
            return false;
        }
        $err.addClass("d-none").text("");
        return true;
    },

    save: function() {
        let validId = this.validateUsername();
        let validPw = this.validatePassword();
        let validPwConfirm = this.validatePasswordConfirm();
        let validEmail = this.validateEmail();
        let validNick = this.validateNickname(false);
        let validConsent = this.validatePrivacyConsent();
        if (!validId || !validPw || !validPwConfirm || !validEmail || !validNick || !validConsent) {
            return;
        }
        if (this.usernameAvailable === false) {
            $("#username-error").removeClass("d-none text-success").addClass("text-danger")
                .text("이미 존재하는 아이디입니다. 다른 아이디를 입력해주세요.");
            $("#username").focus();
            return;
        }
        if (!this.signupEmailVerified) {
            $("#email-verify-status").removeClass("d-none text-primary text-success").addClass("text-danger")
                .text("이메일 인증 확인을 먼저 완료해주세요.");
            return;
        }

        let data = {
            username : ($("#username").val() || "").trim(),
            nickname : $("#nickname").val(),
            password : $("#password").val(),
            confirmPassword : $("#password-confirm").val(),
            email : ($("#email").val() || "").trim(),
            verificationCode : ($("#email-code").val() || "").trim(),
            privacyAgreed : true
        };

        $.ajax({
            type : "POST",
            url : "/auth/joinProc",
            data : JSON.stringify(data),
            contentType : "application/json; charset=utf-8",
            dataType : "json"
        }).done(function(resp){
            if(resp.status === 500) {
                alert(resp.data || "회원가입에 실패하였습니다.");
            } else {
                alert("회원가입이 완료되었습니다.");
                location.href = "/";
            }
        }).fail(function(xhr){
            let msg = (xhr.responseJSON && xhr.responseJSON.data)
                ? xhr.responseJSON.data
                : "회원가입에 실패하였습니다.";
            alert(msg);
        });
    },

    update: function() {
        if (!this.validateNickname(true)) {
            return;
        }

        let emailChanged = this.isUpdateEmailChanged();
        let email = ($("#email").val() || "").trim();
        if (emailChanged) {
            if (!this.validateEmail()) {
                return;
            }
            if (!this.updateEmailVerified) {
                $("#update-email-verify-status").removeClass("d-none text-primary text-success").addClass("text-danger")
                    .text("새 이메일 인증 확인을 먼저 완료해주세요.");
                return;
            }
        }

        let data = {
            nickname : $("#nickname").val(),
            email : email,
            emailVerificationCode : emailChanged ? ($("#update-email-code").val() || "").trim() : null
        };

        $.ajax({
            type : "PUT",
            url : "/user",
            data : JSON.stringify(data),
            contentType : "application/json; charset=utf-8",
            dataType : "json"
        }).done(function(resp){
            alert("회원수정 완료");
            location.href = "/";
        }).fail(function(xhr) {
            let msg = (xhr.responseJSON && xhr.responseJSON.data)
                ? xhr.responseJSON.data
                : "회원수정에 실패하였습니다.";
            alert(msg);
        });
    },

    changePassword: function() {
        let currentPassword = $("#current-password").val() || "";
        let newPassword = $("#new-password").val() || "";
        let confirmPassword = $("#confirm-password").val() || "";

        let valid = true;
        if (!currentPassword.trim()) {
            $("#current-password-error").text("현재 비밀번호를 입력해주세요.").removeClass("d-none");
            valid = false;
        } else {
            $("#current-password-error").addClass("d-none").text("");
        }

        if (!newPassword.trim()) {
            $("#new-password-error").text("새 비밀번호를 입력해주세요.").removeClass("d-none");
            valid = false;
        } else if (newPassword.length < 8) {
            $("#new-password-error").text("새 비밀번호는 8자 이상 입력해주세요.").removeClass("d-none");
            valid = false;
        } else {
            $("#new-password-error").addClass("d-none").text("");
        }

        if (newPassword !== confirmPassword) {
            $("#confirm-password-error").text("새 비밀번호가 일치하지 않습니다.").removeClass("d-none");
            valid = false;
        } else {
            $("#confirm-password-error").addClass("d-none").text("");
        }

        if (!valid) {
            return;
        }

        $.ajax({
            type: "PUT",
            url: "/user/password",
            data: JSON.stringify({
                currentPassword: currentPassword,
                newPassword: newPassword,
                confirmPassword: confirmPassword
            }),
            contentType: "application/json; charset=utf-8",
            dataType: "json"
        }).done(function() {
            alert("비밀번호가 변경되었습니다.");
            location.href = "/user/updateForm";
        }).fail(function(xhr) {
            let msg = (xhr.responseJSON && xhr.responseJSON.data)
                ? xhr.responseJSON.data
                : "비밀번호 변경에 실패했습니다.";
            alert(msg);
        });
    },

    withdraw: function() {
        if (!confirm("정말 탈퇴하시겠습니까? 계정은 복구할 수 없으며, 작성하신 글과 댓글은 '탈퇴한 유저'로 남게 됩니다.")) {
            return;
        }

        let data = {
            password: $("#withdraw-password").val() || ""
        };

        $.ajax({
            type: "DELETE",
            url: "/user",
            data: JSON.stringify(data),
            contentType: "application/json; charset=utf-8",
            dataType: "json"
        }).done(function(resp) {
            alert("회원 탈퇴가 완료되었습니다.");
            location.replace("/");
        }).fail(function(xhr) {
            let msg = (xhr.responseJSON && xhr.responseJSON.data)
                ? xhr.responseJSON.data
                : "회원 탈퇴에 실패했습니다.";
            alert(msg);
        });
    }
};

index.init();