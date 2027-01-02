package com.example.my_blog.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;

import java.sql.Timestamp;
import java.time.LocalDateTime;

@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Entity
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private int id;

    @Column(nullable = false, length = 100, unique = true)
    private String username; // 로그인 식별용 아이디 (화면 공개 노출 대신 nickname 사용)

    @Column(length = 50)
    private String nickname; // 화면에 표시되는 작성자 닉네임 (일반/카카오 모두 직접 수정 가능)

    @JsonIgnore // 이중 방어: 어떤 경로로 직렬화되더라도 비밀번호 해시 노출 차단
    @Column(length = 100)
    private String password;

    @Column(nullable = false, length = 50, unique = true)
    private String email;

    @Enumerated(EnumType.STRING)
    private RoleType role;

    private String oauth;

    // 연속 로그인 실패 횟수 (10회 도달 시 accountLocked = true로 로그인 차단)
    @Column(nullable = false)
    private int failedLoginAttempts;

    @Column(nullable = false)
    private boolean accountLocked;

    @CreationTimestamp
    private Timestamp createDate;

    // 닉네임 6개월 쿨다운 검증용 마지막 닉네임 변경 일시 (NULL이면 최초 변경 가능)
    private Timestamp nicknameUpdatedAt;

    public static final int NICKNAME_CHANGE_COOLDOWN_MONTHS = 6;

    public void prepareRegistration(String username, String encodedPassword, String email, String nickname, RoleType role) {
        this.username = username;
        this.password = encodedPassword;
        this.email = email;
        this.nickname = nickname;
        this.role = role;
    }

    public void changePassword(String encodedPassword) {
        this.password = encodedPassword;
    }

    public void changeNickname(String newNickname, Timestamp changedAt) {
        this.nickname = newNickname;
        this.nicknameUpdatedAt = changedAt;
    }

    public void changeEmail(String newEmail) {
        this.email = newEmail;
    }

    public int recordLoginFailure(int maxFailures) {
        this.failedLoginAttempts += 1;
        if (this.failedLoginAttempts >= maxFailures) {
            this.accountLocked = true;
        }
        return this.failedLoginAttempts;
    }

    public void resetLoginFailures() {
        this.failedLoginAttempts = 0;
        this.accountLocked = false;
    }

    public void resetPasswordAndUnlock(String encodedPassword) {
        this.password = encodedPassword;
        resetLoginFailures();
    }

    public Timestamp getNextNicknameChangeAvailableAt() {
        if (nicknameUpdatedAt == null) {
            return null;
        }
        return Timestamp.valueOf(nicknameUpdatedAt.toLocalDateTime().plusMonths(NICKNAME_CHANGE_COOLDOWN_MONTHS));
    }

    public boolean canChangeNicknameNow() {
        Timestamp nextAvailable = getNextNicknameChangeAvailableAt();
        return nextAvailable == null || !LocalDateTime.now().isBefore(nextAvailable.toLocalDateTime());
    }

    // 기존 DB 회원(nickname == null)과 호환하면서 카카오 유저의 이메일 노출을 방지하는 표시 이름 헬퍼
    public String getDisplayName() {
        if (nickname != null && !nickname.isBlank()) {
            return nickname;
        }
        if ("kakao".equals(oauth)) {
            int idx = (username != null) ? username.lastIndexOf("_") : -1;
            String suffix = (idx != -1 && idx + 1 < username.length())
                    ? username.substring(idx + 1)
                    : String.valueOf(id);
            String shortId = suffix.length() > 4 ? suffix.substring(suffix.length() - 4) : suffix;
            return "카카오유저_" + shortId;
        }
        return username;
    }
}
