package com.example.my_blog.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Map;

/**
 * Spring Boot 3.5 공식 RestClient로 Resend Transactional Email API를 호출하는 경량 메일 발송기.
 * 별도 SMTP 의존성 없이 HTTPS 443 포트로 발송한다.
 */
@Slf4j
@Service
public class ResendEmailService {

    private static final String RESEND_API_URL = "https://api.resend.com/emails";

    private final String apiKey;
    private final String fromAddress;

    public ResendEmailService(
            @Value("${resend.api-key:}") String apiKey,
            @Value("${resend.from:COCOmi <noreply@cocomi.cloud>}") String fromAddress) {
        this.apiKey = apiKey;
        this.fromAddress = fromAddress;
    }

    public void sendVerificationCode(String toEmail, String purpose, String code) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalArgumentException("이메일 발송 설정(RESEND_API_KEY)이 아직 구성되지 않았습니다.");
        }

        String title;
        if (EmailVerificationService.PURPOSE_RESET_PASSWORD.equals(purpose)) {
            title = "비밀번호 재설정 및 계정 잠금 해제";
        } else if (EmailVerificationService.PURPOSE_CURRENT_EMAIL.equals(purpose)) {
            title = "현재 이메일 본인 확인";
        } else if (EmailVerificationService.PURPOSE_CHANGE_EMAIL.equals(purpose)) {
            title = "새 이메일 주소 변경 인증";
        } else {
            title = "회원가입 이메일 인증";
        }
        String subject = "[COCOmi] " + title + " 인증번호 안내";
        String html = "<div style=\"font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', sans-serif; max-width: 480px; margin: 0 auto; padding: 24px; border: 1px solid #dbeafe; border-radius: 12px;\">"
                + "<h2 style=\"color: #1d4ed8; margin: 0 0 12px;\">COCOmi " + title + "</h2>"
                + "<p style=\"color: #334155; font-size: 14px; line-height: 1.6;\">아래 6자리 인증번호를 입력해 인증을 완료해주세요. 인증번호는 <strong>5분간</strong> 유효합니다.</p>"
                + "<div style=\"margin: 20px 0; padding: 16px; background: #eff6ff; border-radius: 8px; text-align: center; font-size: 28px; font-weight: 800; letter-spacing: 6px; color: #1e3a8a;\">"
                + code
                + "</div>"
                + "<p style=\"color: #94a3b8; font-size: 12px; margin: 0;\">본인이 요청하지 않으셨다면 이 메일을 무시하셔도 됩니다.</p>"
                + "</div>";

        Map<String, Object> body = Map.of(
                "from", fromAddress,
                "to", List.of(toEmail),
                "subject", subject,
                "html", html
        );

        try {
            RestClient.create()
                    .post()
                    .uri(RESEND_API_URL)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey.trim())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .toBodilessEntity();
            log.info("Verification email dispatched via Resend: purpose={}", purpose);
        } catch (Exception e) {
            log.error("Resend email dispatch failed: purpose={}, reason={}", purpose, e.getMessage());
            throw new IllegalStateException("인증 메일 발송에 실패했습니다. 잠시 후 다시 시도해주세요.");
        }
    }
}
