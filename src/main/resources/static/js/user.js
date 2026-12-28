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
    signupEmailVerified: false,
    resetEmailVerified: false,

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
            $("#username").on("input", () => this.validateUsername());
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
        }
        if ($("#btn-reset-password").length > 0) {
            $("#reset-email").on("input", () => {
                this.resetEmailVerified = false;
                $("#reset-verify-status").addClass("d-none").text("");
            });
        }
        if ($("#btn-update").length > 0) {
            $("#nickname").on("input", () => this.validateNickname(true));
        }
    },

    validateUsername: function() {
        let username = ($("#username").val() || "").trim();
        let $err = $("#username-error");
        if (!username) {
            $err.text("아이디를 입력해주세요.").removeClass("d-none");
            return false;
        }
        if (username.length < 4) {
            $err.text("아이디는 4자 이상 입력해주세요.").removeClass("d-none");
            return false;
        }
        if (!USERNAME_REGEX.test(username)) {
            $err.text("아이디는 영문과 숫자를 조합해서 입력해주세요. (한글·특수문자 불가)").removeClass("d-none");
            return false;
        }
        $err.addClass("d-none").text("");
        return true;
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

    sendVerificationEmail: function(purpose) {
        let isReset = (purpose === "RESET_PASSWORD");
        let email = ($(isReset ? "#reset-email" : "#email").val() || "").trim();
        let username = isReset ? ($("#reset-username").val() || "").trim() : null;
        let $btn = $(isReset ? "#btn-reset-email-send" : "#btn-email-send");
        let $status = $(isReset ? "#reset-verify-status" : "#email-verify-status");

        if (isReset && !username) {
            alert("아이디를 먼저 입력해주세요.");
            return;
        }
        if (!email || !EMAIL_REGEX.test(email)) {
            alert("올바른 이메일 주소를 입력해주세요.");
            return;
        }

        $btn.prop("disabled", true).text(isReset ? "발송 중..." : "확인 중...");
        $.ajax({
            type: "POST",
            url: "/api/auth/email/send",
            data: JSON.stringify({ email: email, purpose: purpose, username: username }),
            contentType: "application/json; charset=utf-8",
            dataType: "json"
        }).done((resp) => {
            if (isReset) {
                this.resetEmailVerified = false;
            } else {
                this.signupEmailVerified = false;
                // 중복 체크 통과 + 인증번호 발송 성공 시에만 인증번호 입력 영역 노출
                $("#email-verify-group").removeClass("d-none");
                $("#email-code").focus();
            }
            $status.removeClass("d-none text-danger text-success").addClass("text-primary")
                .text((resp && resp.data) ? resp.data : "인증번호가 발송되었습니다.");
        }).fail((xhr) => {
            let msg = (xhr.responseJSON && xhr.responseJSON.data) ? xhr.responseJSON.data : "인증번호 발송에 실패했습니다.";
            $status.removeClass("d-none text-primary text-success").addClass("text-danger").text(msg);
        }).always(() => {
            $btn.prop("disabled", false).text(isReset ? "인증번호 발송" : "이메일 확인");
        });
    },

    verifyEmailCode: function(purpose) {
        let isReset = (purpose === "RESET_PASSWORD");
        let email = ($(isReset ? "#reset-email" : "#email").val() || "").trim();
        let code = ($(isReset ? "#reset-code" : "#email-code").val() || "").trim();
        let $status = $(isReset ? "#reset-verify-status" : "#email-verify-status");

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
            if (isReset) {
                this.resetEmailVerified = true;
            } else {
                this.signupEmailVerified = true;
            }
            $status.removeClass("d-none text-primary text-danger").addClass("text-success")
                .text((resp && resp.data) ? resp.data : "이메일 인증이 완료되었습니다.");
        }).fail((xhr) => {
            if (isReset) {
                this.resetEmailVerified = false;
            } else {
                this.signupEmailVerified = false;
            }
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

    save: function() {
        let validId = this.validateUsername();
        let validPw = this.validatePassword();
        let validPwConfirm = this.validatePasswordConfirm();
        let validEmail = this.validateEmail();
        let validNick = this.validateNickname(false);
        if (!validId || !validPw || !validPwConfirm || !validEmail || !validNick) {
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
            verificationCode : ($("#email-code").val() || "").trim()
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

        let data = {
            id : $("#id").val(),
            username : $("#username").val(),
            nickname : $("#nickname").val(),
            email : $("#email").val()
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