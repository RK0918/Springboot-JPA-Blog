package com.example.my_blog.service;

import com.example.my_blog.model.EmailVerification;
import com.example.my_blog.model.User;
import com.example.my_blog.repository.EmailVerificationRepository;
import com.example.my_blog.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Locale;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class EmailVerificationService {

    public static final String PURPOSE_SIGNUP = "SIGNUP";
    public static final String PURPOSE_RESET_PASSWORD = "RESET_PASSWORD";
    public static final String PURPOSE_CURRENT_EMAIL = "CURRENT_EMAIL";
    public static final String PURPOSE_CHANGE_EMAIL = "CHANGE_EMAIL";

    private static final int CODE_TTL_MINUTES = 5;
    private static final long RESEND_COOLDOWN_SECONDS = 60L;
    private static final int MAX_VERIFY_ATTEMPTS = 5;
    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final EmailVerificationRepository emailVerificationRepository;
    private final UserRepository userRepository;
    private final BCryptPasswordEncoder encoder;
    private final ResendEmailService resendEmailService;
    private final UserService userService;

    @Transactional
    public void sendCode(String rawEmail, String rawPurpose, String rawUsername) {
        String email = normalizeEmail(rawEmail);
        String purpose = normalizePurpose(rawPurpose);

        if (PURPOSE_SIGNUP.equals(purpose) || PURPOSE_CHANGE_EMAIL.equals(purpose)) {
            if (userRepository.existsByEmailIgnoreCase(email)) {
                throw new IllegalArgumentException("이미 가입된 이메일입니다.");
            }
        } else if (PURPOSE_RESET_PASSWORD.equals(purpose)) {
            String username = (rawUsername == null) ? "" : rawUsername.trim();
            if (username.isEmpty()) {
                throw new IllegalArgumentException("아이디를 입력해주세요.");
            }
            User user = userRepository.findByUsername(username)
                    .orElseThrow(() -> new IllegalArgumentException("일치하는 회원 정보를 찾을 수 없습니다."));
            if (user.getOauth() != null && !user.getOauth().isEmpty()) {
                throw new IllegalArgumentException("소셜 로그인 회원은 비밀번호 재설정을 이용할 수 없습니다.");
            }
            if (user.getEmail() == null || !user.getEmail().trim().equalsIgnoreCase(email)) {
                throw new IllegalArgumentException("가입 시 등록한 이메일과 일치하지 않습니다.");
            }
        }

        // 60초 내 재발송 어뷰징 차단
        Instant now = Instant.now();
        emailVerificationRepository.findTop1ByEmailAndPurposeOrderByIdDesc(email, purpose).ifPresent(latest -> {
            if (latest.getCreateDate() != null) {
                Instant allowedAfter = latest.getCreateDate().toInstant().plusSeconds(RESEND_COOLDOWN_SECONDS);
                if (now.isBefore(allowedAfter)) {
                    throw new IllegalArgumentException("인증번호는 1분 후에 다시 요청할 수 있습니다.");
                }
            }
        });

        String rawCode = String.format("%06d", SECURE_RANDOM.nextInt(1_000_000));
        EmailVerification verification = EmailVerification.builder()
                .email(email)
                .purpose(purpose)
                .codeHash(encoder.encode(rawCode))
                .attemptCount(0)
                .verified(false)
                .consumed(false)
                .expiresAt(Timestamp.from(now.plus(CODE_TTL_MINUTES, ChronoUnit.MINUTES)))
                .build();

        emailVerificationRepository.save(verification);
        resendEmailService.sendVerificationCode(email, purpose, rawCode);
    }

    @Transactional(noRollbackFor = IllegalArgumentException.class)
    public void verifyCode(String rawEmail, String rawPurpose, String rawCode) {
        String email = normalizeEmail(rawEmail);
        String purpose = normalizePurpose(rawPurpose);
        String code = (rawCode == null) ? "" : rawCode.trim();
        if (code.isEmpty()) {
            throw new IllegalArgumentException("인증번호를 입력해주세요.");
        }

        EmailVerification record = emailVerificationRepository.findTop1ByEmailAndPurposeOrderByIdDesc(email, purpose)
                .orElseThrow(() -> new IllegalArgumentException("인증번호를 먼저 발송해주세요."));

        if (record.isConsumed()) {
            throw new IllegalArgumentException("이미 사용된 인증번호입니다. 새로 발송해주세요.");
        }
        if (record.getExpiresAt() == null || Instant.now().isAfter(record.getExpiresAt().toInstant())) {
            throw new IllegalArgumentException("인증번호 유효시간(5분)이 만료되었습니다. 다시 발송해주세요.");
        }
        if (record.getAttemptCount() >= MAX_VERIFY_ATTEMPTS) {
            throw new IllegalArgumentException("인증번호 오입력 횟수(5회)를 초과했습니다. 새로 발송해주세요.");
        }
        if (!encoder.matches(code, record.getCodeHash())) {
            record.setAttemptCount(record.getAttemptCount() + 1);
            emailVerificationRepository.save(record);
            int remaining = MAX_VERIFY_ATTEMPTS - record.getAttemptCount();
            throw new IllegalArgumentException(
                    remaining > 0
                            ? "인증번호가 일치하지 않습니다. (남은 시도 " + remaining + "회)"
                            : "인증번호 오입력 횟수(5회)를 초과했습니다. 새로 발송해주세요."
            );
        }

        record.setVerified(true);
        emailVerificationRepository.save(record);
    }

    /**
     * 최종 회원가입/비밀번호 재설정 시점에 인증 완료된 1회용 코드를 검증·소비한다.
     */
    @Transactional
    public void consumeVerifiedCode(String rawEmail, String rawPurpose, String rawCode) {
        String email = normalizeEmail(rawEmail);
        String purpose = normalizePurpose(rawPurpose);
        String code = (rawCode == null) ? "" : rawCode.trim();
        if (code.isEmpty()) {
            throw new IllegalArgumentException("이메일 인증을 먼저 완료해주세요.");
        }

        EmailVerification record = emailVerificationRepository.findTop1ByEmailAndPurposeOrderByIdDesc(email, purpose)
                .orElseThrow(() -> new IllegalArgumentException("이메일 인증을 먼저 완료해주세요."));

        if (record.isConsumed()) {
            throw new IllegalArgumentException("이미 사용된 인증번호입니다. 다시 인증해주세요.");
        }
        if (!record.isVerified()) {
            throw new IllegalArgumentException("인증번호 확인을 먼저 완료해주세요.");
        }
        if (record.getExpiresAt() == null || Instant.now().isAfter(record.getExpiresAt().toInstant())) {
            throw new IllegalArgumentException("이메일 인증 유효시간이 만료되었습니다. 다시 인증해주세요.");
        }
        if (!encoder.matches(code, record.getCodeHash())) {
            throw new IllegalArgumentException("인증번호가 일치하지 않습니다.");
        }

        record.setConsumed(true);
        emailVerificationRepository.save(record);
    }

    /**
     * 이메일 인증 코드 소비와 회원가입을 단일 트랜잭션으로 묶어,
     * 아이디·닉네임 중복 등으로 가입이 실패하면 인증 코드 소비도 함께 롤백된다.
     */
    @Transactional
    public void registerWithVerifiedEmail(User user, String verificationCode) {
        consumeVerifiedCode(user.getEmail(), PURPOSE_SIGNUP, verificationCode);
        userService.register(user);
    }

    /**
     * 이메일 인증 코드 소비와 비밀번호 재설정·잠금 해제를 단일 트랜잭션으로 처리한다.
     */
    @Transactional
    public void resetPasswordWithVerifiedEmail(
            String username, String email, String code, String newPassword, String confirmPassword) {
        consumeVerifiedCode(email, PURPOSE_RESET_PASSWORD, code);
        userService.resetPasswordAndUnlock(username, email, newPassword, confirmPassword);
    }

    /**
     * 이메일 변경 4단계 완료 시 현재 이메일 인증 코드와 새 이메일 인증 코드를 모두 1회 소비하고
     * 현재 비밀번호 재검증 후 이메일을 단일 트랜잭션으로 변경한다.
     */
    @Transactional
    public User changeEmailWithVerifications(
            int loginUserId,
            String currentPassword,
            String currentEmail,
            String currentEmailCode,
            String newEmail,
            String newEmailCode) {
        consumeVerifiedCode(currentEmail, PURPOSE_CURRENT_EMAIL, currentEmailCode);
        consumeVerifiedCode(newEmail, PURPOSE_CHANGE_EMAIL, newEmailCode);
        return userService.changeEmail(loginUserId, currentPassword, newEmail);
    }

    private String normalizeEmail(String rawEmail) {
        String email = (rawEmail == null) ? "" : rawEmail.trim().toLowerCase(Locale.ROOT);
        if (email.isEmpty() || !EMAIL_PATTERN.matcher(email).matches()) {
            throw new IllegalArgumentException("올바른 이메일 주소를 입력해주세요.");
        }
        return email;
    }

    private String normalizePurpose(String rawPurpose) {
        if (PURPOSE_SIGNUP.equals(rawPurpose)
                || PURPOSE_RESET_PASSWORD.equals(rawPurpose)
                || PURPOSE_CURRENT_EMAIL.equals(rawPurpose)
                || PURPOSE_CHANGE_EMAIL.equals(rawPurpose)) {
            return rawPurpose;
        }
        throw new IllegalArgumentException("지원하지 않는 인증 요청입니다.");
    }
}
