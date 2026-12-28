package com.example.my_blog.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;

import java.sql.Timestamp;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Entity
public class EmailVerification {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private int id;

    @Column(nullable = false, length = 100)
    private String email;

    @Column(nullable = false, length = 20)
    private String purpose; // SIGNUP | RESET_PASSWORD

    // 6자리 인증번호는 평문이 아닌 BCrypt 해시로 저장
    @Column(nullable = false, length = 100)
    private String codeHash;

    // 브루트포스 방어용 인증 오입력 횟수 (5회 초과 시 코드 무효화)
    @Column(nullable = false)
    private int attemptCount;

    @Column(nullable = false)
    private boolean verified;

    // 1회용 소비 플래그 (같은 인증번호 재사용 리플레이 방지)
    @Column(nullable = false)
    private boolean consumed;

    @Column(nullable = false)
    private Timestamp expiresAt;

    @CreationTimestamp
    private Timestamp createDate;
}
