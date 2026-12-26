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
    init: function() {
        $("#btn-save").on("click", ()=> {
            this.save();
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
            $("#password").on("input", () => this.validatePassword());
            $("#email").on("input", () => this.validateEmail());
            $("#nickname").on("input", () => this.validateNickname(false));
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
        $err.addClass("d-none").text("");
        return true;
    },

    validateEmail: function() {
        let email = ($("#email").val() || "").trim();
        let $warn = $("#email-warning");
        // 이메일은 선택 항목이므로 공란이면 정상 통과
        if (!email) {
            $warn.addClass("d-none");
            return true;
        }
        if (!EMAIL_REGEX.test(email)) {
            $warn.text("형식에 맞지 않습니다").removeClass("d-none");
            return false;
        }
        $warn.addClass("d-none");
        return true;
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
        let validEmail = this.validateEmail();
        let validNick = this.validateNickname(false);
        if (!validId || !validPw || !validEmail || !validNick) {
            return;
        }

        let data = {
            username : ($("#username").val() || "").trim(),
            nickname : $("#nickname").val(),
            password : $("#password").val(),
            email : ($("#email").val() || "").trim()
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