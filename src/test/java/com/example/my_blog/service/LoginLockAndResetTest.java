package com.example.my_blog.service;

import com.example.my_blog.config.auth.LoginFailureHandler;
import com.example.my_blog.config.auth.LoginSuccessHandler;
import com.example.my_blog.config.auth.PrincipalDetail;
import com.example.my_blog.model.User;
import com.example.my_blog.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class LoginLockAndResetTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private BCryptPasswordEncoder encoder;

    @InjectMocks
    private UserService userService;

    @Test
    void 로그인_실패_누적은_9회까지_잠기지않고_10회_도달시_계정을_잠근다() {
        User user = User.builder()
                .id(1)
                .username("user01")
                .failedLoginAttempts(8)
                .accountLocked(false)
                .build();
        when(userRepository.findByUsername("user01")).thenReturn(Optional.of(user));

        assertThat(userService.recordLoginFailure("user01")).isEqualTo(9);
        assertThat(user.isAccountLocked()).isFalse();
        assertThat(new PrincipalDetail(user).isAccountNonLocked()).isTrue();

        assertThat(userService.recordLoginFailure("user01")).isEqualTo(10);
        assertThat(user.isAccountLocked()).isTrue();
        assertThat(new PrincipalDetail(user).isAccountNonLocked()).isFalse();

        // 소셜 계정·없는 계정은 -1 반환(잠금 대상 제외)
        User kakao = User.builder().username("kakao_1").oauth("kakao").build();
        when(userRepository.findByUsername("kakao_1")).thenReturn(Optional.of(kakao));
        when(userRepository.findByUsername("nobody")).thenReturn(Optional.empty());
        assertThat(userService.recordLoginFailure("kakao_1")).isEqualTo(-1);
        assertThat(userService.recordLoginFailure("nobody")).isEqualTo(-1);
    }

    @Test
    void 비밀번호_재설정시_새_비밀번호를_암호화하고_실패횟수와_잠금을_함께_해제한다() {
        User locked = User.builder()
                .id(1)
                .username("user01")
                .email("user01@test.com")
                .password("oldHash")
                .failedLoginAttempts(10)
                .accountLocked(true)
                .build();
        when(userRepository.findByUsername("user01")).thenReturn(Optional.of(locked));
        when(encoder.encode("newPass1234")).thenReturn("newEncodedHash");

        userService.resetPasswordAndUnlock("user01", "USER01@test.com", "newPass1234", "newPass1234");

        assertThat(locked.getPassword()).isEqualTo("newEncodedHash");
        assertThat(locked.getFailedLoginAttempts()).isZero();
        assertThat(locked.isAccountLocked()).isFalse();
        assertThat(new PrincipalDetail(locked).isAccountNonLocked()).isTrue();
    }

    @Test
    void 비밀번호_재설정은_소셜계정_이메일불일치_짧은비밀번호_확인불일치를_거부한다() {
        User kakao = User.builder().username("kakao_1").oauth("kakao").email("k@test.com").build();
        when(userRepository.findByUsername("kakao_1")).thenReturn(Optional.of(kakao));
        assertThatThrownBy(() -> userService.resetPasswordAndUnlock("kakao_1", "k@test.com", "12345678", "12345678"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("소셜 로그인 회원은 비밀번호를 재설정할 수 없습니다.");

        User general = User.builder().username("user01").email("real@test.com").build();
        when(userRepository.findByUsername("user01")).thenReturn(Optional.of(general));
        assertThatThrownBy(() -> userService.resetPasswordAndUnlock("user01", "wrong@test.com", "12345678", "12345678"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("가입 시 등록한 이메일과 일치하지 않습니다.");
        assertThatThrownBy(() -> userService.resetPasswordAndUnlock("user01", "real@test.com", "1234567", "1234567"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("새 비밀번호는 8자 이상 입력해주세요.");
        assertThatThrownBy(() -> userService.resetPasswordAndUnlock("user01", "real@test.com", "12345678", "87654321"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("새 비밀번호가 일치하지 않습니다.");
    }

    @Test
    void 로그인_실패와_성공_핸들러가_잠금여부와_실패횟수에_맞게_리다이렉트하고_초기화한다() throws Exception {
        UserService mockUserService = mock(UserService.class);
        LoginFailureHandler failureHandler = new LoginFailureHandler(mockUserService);
        LoginSuccessHandler successHandler = new LoginSuccessHandler(mockUserService);

        // 이미 잠긴 계정(LockedException)
        MockHttpServletRequest reqLocked = new MockHttpServletRequest();
        MockHttpServletResponse resLocked = new MockHttpServletResponse();
        failureHandler.onAuthenticationFailure(reqLocked, resLocked, new LockedException("locked"));
        assertThat(resLocked.getRedirectedUrl()).isEqualTo("/auth/loginForm?error=locked");

        // 3회째 비밀번호 오입력
        when(mockUserService.recordLoginFailure("user01")).thenReturn(3);
        MockHttpServletRequest req3 = new MockHttpServletRequest();
        req3.setParameter("username", "user01");
        MockHttpServletResponse res3 = new MockHttpServletResponse();
        failureHandler.onAuthenticationFailure(req3, res3, new BadCredentialsException("bad"));
        assertThat(res3.getRedirectedUrl()).isEqualTo("/auth/loginForm?error=bad&attempts=3");

        // 10회째 비밀번호 오입력 -> 잠금 안내로 전환
        when(mockUserService.recordLoginFailure("user01")).thenReturn(10);
        MockHttpServletRequest req10 = new MockHttpServletRequest();
        req10.setParameter("username", "user01");
        MockHttpServletResponse res10 = new MockHttpServletResponse();
        failureHandler.onAuthenticationFailure(req10, res10, new BadCredentialsException("bad"));
        assertThat(res10.getRedirectedUrl()).isEqualTo("/auth/loginForm?error=locked");

        // 존재하지 않는 계정(-1) -> attempts 미노출
        when(mockUserService.recordLoginFailure("unknown")).thenReturn(-1);
        MockHttpServletRequest reqUnknown = new MockHttpServletRequest();
        reqUnknown.setParameter("username", "unknown");
        MockHttpServletResponse resUnknown = new MockHttpServletResponse();
        failureHandler.onAuthenticationFailure(reqUnknown, resUnknown, new BadCredentialsException("bad"));
        assertThat(resUnknown.getRedirectedUrl()).isEqualTo("/auth/loginForm?error=bad");

        // 로그인 성공 시 실패 카운트 초기화 및 홈 리다이렉트
        MockHttpServletRequest reqSuccess = new MockHttpServletRequest();
        MockHttpServletResponse resSuccess = new MockHttpServletResponse();
        successHandler.onAuthenticationSuccess(
                reqSuccess, resSuccess, new UsernamePasswordAuthenticationToken("user01", null, List.of()));
        verify(mockUserService, times(1)).resetLoginFailures("user01");
        assertThat(resSuccess.getRedirectedUrl()).isEqualTo("/");
    }
}
