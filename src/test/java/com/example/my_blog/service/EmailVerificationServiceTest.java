package com.example.my_blog.service;

import com.example.my_blog.model.EmailVerification;
import com.example.my_blog.model.User;
import com.example.my_blog.repository.EmailVerificationRepository;
import com.example.my_blog.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EmailVerificationServiceTest {

    @Mock
    private EmailVerificationRepository emailVerificationRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private ResendEmailService resendEmailService;

    @Mock
    private UserService userService;

    private BCryptPasswordEncoder encoder;
    private EmailVerificationService emailVerificationService;

    @BeforeEach
    void setUp() {
        encoder = new BCryptPasswordEncoder();
        emailVerificationService = new EmailVerificationService(
                emailVerificationRepository,
                userRepository,
                encoder,
                resendEmailService,
                userService
        );
    }

    @Test
    void 회원가입_인증번호_발송시_6자리_코드를_해시로_저장하고_메일을_발송한다() {
        when(emailVerificationRepository.findTop1ByEmailAndPurposeOrderByIdDesc("user@test.com", "SIGNUP"))
                .thenReturn(Optional.empty());

        emailVerificationService.sendCode("  User@Test.com ", "SIGNUP", null);

        ArgumentCaptor<EmailVerification> savedCaptor = ArgumentCaptor.forClass(EmailVerification.class);
        ArgumentCaptor<String> rawCodeCaptor = ArgumentCaptor.forClass(String.class);
        verify(emailVerificationRepository).save(savedCaptor.capture());
        verify(resendEmailService).sendVerificationCode(eq("user@test.com"), eq("SIGNUP"), rawCodeCaptor.capture());

        String rawCode = rawCodeCaptor.getValue();
        EmailVerification saved = savedCaptor.getValue();
        assertThat(rawCode).matches("\\d{6}");
        assertThat(saved.getEmail()).isEqualTo("user@test.com");
        assertThat(saved.getCodeHash()).isNotEqualTo(rawCode);
        assertThat(encoder.matches(rawCode, saved.getCodeHash())).isTrue();
        assertThat(saved.isVerified()).isFalse();
        assertThat(saved.isConsumed()).isFalse();
    }

    @Test
    void 회원가입_인증번호_발송시_이미_가입된_이메일이면_발송하지않고_차단한다() {
        when(userRepository.existsByEmailIgnoreCase("dup@test.com")).thenReturn(true);

        assertThatThrownBy(() -> emailVerificationService.sendCode("DUP@test.com", "SIGNUP", null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("이미 가입된 이메일입니다.");
        verify(emailVerificationRepository, never()).save(any());
        verify(resendEmailService, never()).sendVerificationCode(any(), any(), any());
    }

    @Test
    void 재발송_쿨다운_60초_이내에는_중복_발송이_차단된다() {
        EmailVerification recent = EmailVerification.builder()
                .email("user@test.com")
                .purpose("SIGNUP")
                .createDate(Timestamp.from(Instant.now().minusSeconds(20)))
                .build();
        when(emailVerificationRepository.findTop1ByEmailAndPurposeOrderByIdDesc("user@test.com", "SIGNUP"))
                .thenReturn(Optional.of(recent));

        assertThatThrownBy(() -> emailVerificationService.sendCode("user@test.com", "SIGNUP", null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("인증번호는 1분 후에 다시 요청할 수 있습니다.");
        verify(resendEmailService, never()).sendVerificationCode(any(), any(), any());
    }

    @Test
    void 비밀번호_재설정_인증발송은_존재하지않거나_소셜이거나_이메일불일치_계정을_차단한다() {
        when(userRepository.findByUsername("missing")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> emailVerificationService.sendCode("a@test.com", "RESET_PASSWORD", "missing"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("일치하는 회원 정보를 찾을 수 없습니다.");

        User kakao = User.builder().username("kakao_1").oauth("kakao").email("k@test.com").build();
        when(userRepository.findByUsername("kakao_1")).thenReturn(Optional.of(kakao));
        assertThatThrownBy(() -> emailVerificationService.sendCode("k@test.com", "RESET_PASSWORD", "kakao_1"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("소셜 로그인 회원은 비밀번호 재설정을 이용할 수 없습니다.");

        User general = User.builder().username("user01").email("real@test.com").build();
        when(userRepository.findByUsername("user01")).thenReturn(Optional.of(general));
        assertThatThrownBy(() -> emailVerificationService.sendCode("other@test.com", "RESET_PASSWORD", "user01"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("가입 시 등록한 이메일과 일치하지 않습니다.");
    }

    @Test
    void 인증번호_검증은_오입력시_횟수를_누적하고_5회초과와_만료를_차단하며_정상코드만_인증완료한다() {
        EmailVerification record = EmailVerification.builder()
                .email("user@test.com")
                .purpose("SIGNUP")
                .codeHash(encoder.encode("123456"))
                .attemptCount(0)
                .verified(false)
                .consumed(false)
                .expiresAt(Timestamp.from(Instant.now().plus(5, ChronoUnit.MINUTES)))
                .build();
        when(emailVerificationRepository.findTop1ByEmailAndPurposeOrderByIdDesc("user@test.com", "SIGNUP"))
                .thenReturn(Optional.of(record));

        assertThatThrownBy(() -> emailVerificationService.verifyCode("user@test.com", "SIGNUP", "000000"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("남은 시도 4회");
        assertThat(record.getAttemptCount()).isEqualTo(1);
        assertThat(record.isVerified()).isFalse();

        // 정상 코드 검증 성공
        emailVerificationService.verifyCode("user@test.com", "SIGNUP", "123456");
        assertThat(record.isVerified()).isTrue();

        // 5회 초과 차단
        record.setAttemptCount(5);
        assertThatThrownBy(() -> emailVerificationService.verifyCode("user@test.com", "SIGNUP", "123456"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("오입력 횟수(5회)를 초과");

        // 만료 차단
        record.setAttemptCount(0);
        record.setExpiresAt(Timestamp.from(Instant.now().minusSeconds(1)));
        assertThatThrownBy(() -> emailVerificationService.verifyCode("user@test.com", "SIGNUP", "123456"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("유효시간(5분)이 만료");
    }

    @Test
    void 인증완료된_코드는_1회만_소비되어_회원가입과_비밀번호재설정에_사용된다() {
        EmailVerification signupRecord = EmailVerification.builder()
                .email("new@test.com")
                .purpose("SIGNUP")
                .codeHash(encoder.encode("654321"))
                .verified(true)
                .consumed(false)
                .expiresAt(Timestamp.from(Instant.now().plus(5, ChronoUnit.MINUTES)))
                .build();
        when(emailVerificationRepository.findTop1ByEmailAndPurposeOrderByIdDesc("new@test.com", "SIGNUP"))
                .thenReturn(Optional.of(signupRecord));

        User newUser = User.builder().username("user01").password("12345678").email("new@test.com").build();
        emailVerificationService.registerWithVerifiedEmail(newUser, "654321");

        assertThat(signupRecord.isConsumed()).isTrue();
        verify(userService, times(1)).register(newUser);

        // 동일 코드 재사용(리플레이) 차단
        assertThatThrownBy(() -> emailVerificationService.registerWithVerifiedEmail(newUser, "654321"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("이미 사용된 인증번호입니다. 다시 인증해주세요.");

        // 미인증 상태 차단
        EmailVerification unverified = EmailVerification.builder()
                .email("reset@test.com")
                .purpose("RESET_PASSWORD")
                .codeHash(encoder.encode("111222"))
                .verified(false)
                .consumed(false)
                .expiresAt(Timestamp.from(Instant.now().plus(5, ChronoUnit.MINUTES)))
                .build();
        when(emailVerificationRepository.findTop1ByEmailAndPurposeOrderByIdDesc("reset@test.com", "RESET_PASSWORD"))
                .thenReturn(Optional.of(unverified));

        assertThatThrownBy(() -> emailVerificationService.resetPasswordWithVerifiedEmail(
                "user01", "reset@test.com", "111222", "newpass123", "newpass123"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("인증번호 확인을 먼저 완료해주세요.");
        verify(userService, never()).resetPasswordAndUnlock(any(), any(), any(), any());
    }

    @Test
    void 회원수정시_이메일을_바꾸지않으면_인증없이_수정되고_새이메일로_변경시에는_인증코드가_필수다() {
        User sameEmailReq = User.builder().id(1).nickname("새닉").email("old@test.com").build();
        when(userService.updateProfile(sameEmailReq)).thenReturn(sameEmailReq);

        emailVerificationService.updateProfileWithEmailCheck(sameEmailReq, "old@test.com", null);
        verify(userService, times(1)).updateProfile(sameEmailReq);
        verify(emailVerificationRepository, never()).findTop1ByEmailAndPurposeOrderByIdDesc(any(), eq("CHANGE_EMAIL"));

        // 새 이메일로 변경 시 인증 코드 누락 차단
        User changeReq = User.builder().id(1).nickname("새닉").email("new@test.com").build();
        assertThatThrownBy(() -> emailVerificationService.updateProfileWithEmailCheck(changeReq, "old@test.com", ""))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("이메일 인증을 먼저 완료해주세요.");
        verify(userService, never()).updateProfile(changeReq);

        // 인증 완료된 CHANGE_EMAIL 코드가 있으면 소비 후 프로필 수정 성공
        EmailVerification verifiedChange = EmailVerification.builder()
                .email("new@test.com")
                .purpose("CHANGE_EMAIL")
                .codeHash(encoder.encode("777888"))
                .verified(true)
                .consumed(false)
                .expiresAt(Timestamp.from(Instant.now().plus(5, ChronoUnit.MINUTES)))
                .build();
        when(emailVerificationRepository.findTop1ByEmailAndPurposeOrderByIdDesc("new@test.com", "CHANGE_EMAIL"))
                .thenReturn(Optional.of(verifiedChange));
        when(userService.updateProfile(changeReq)).thenReturn(changeReq);

        emailVerificationService.updateProfileWithEmailCheck(changeReq, "old@test.com", "777888");
        assertThat(verifiedChange.isConsumed()).isTrue();
        verify(userService, times(1)).updateProfile(changeReq);
    }
}
