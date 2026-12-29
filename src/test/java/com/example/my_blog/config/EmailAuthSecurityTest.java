package com.example.my_blog.config;

import com.example.my_blog.config.auth.PrincipalDetail;
import com.example.my_blog.controller.UserController;
import com.example.my_blog.controller.api.EmailAuthApiController;
import com.example.my_blog.controller.api.UserApiController;
import com.example.my_blog.model.RoleType;
import com.example.my_blog.model.User;
import com.example.my_blog.service.EmailVerificationService;
import com.example.my_blog.service.UserService;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextImpl;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest({EmailAuthApiController.class, UserApiController.class, UserController.class})
@Import(SecurityConfig.class)
@TestPropertySource(properties = {
        "cos.key=test-cos-key",
        "kakao.client-id=test-kakao-client",
        "kakao.redirect-uri=http://localhost:8000/auth/kakao/callback"
})
class EmailAuthSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private EmailVerificationService emailVerificationService;

    @MockitoBean
    private UserService userService;

    @Test
    void 비로그인_사용자는_비밀번호재설정_화면과_이메일인증_API에_접근할_수_있다() throws Exception {
        mockMvc.perform(get("/auth/resetPasswordForm"))
                .andExpect(status().isOk())
                .andExpect(view().name("user/resetPasswordForm"));

        mockMvc.perform(post("/api/auth/email/send")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"user@test.com\",\"purpose\":\"SIGNUP\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(200));
        verify(emailVerificationService).sendCode("user@test.com", "SIGNUP", null);

        mockMvc.perform(post("/api/auth/email/verify")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"user@test.com\",\"purpose\":\"SIGNUP\",\"code\":\"123456\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(200));
        verify(emailVerificationService).verifyCode("user@test.com", "SIGNUP", "123456");

        mockMvc.perform(post("/api/auth/password/reset")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"user01\",\"email\":\"user@test.com\",\"code\":\"123456\",\"newPassword\":\"newPass123\",\"confirmPassword\":\"newPass123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(200));
        verify(emailVerificationService).resetPasswordWithVerifiedEmail(
                "user01", "user@test.com", "123456", "newPass123", "newPass123");
    }

    @Test
    void GlobalExceptionHandler는_검증실패시_400_서버오류시_500_HTTP상태코드를_정확히_반환한다() throws Exception {
        doThrow(new IllegalArgumentException("인증번호는 1분 후에 다시 요청할 수 있습니다."))
                .when(emailVerificationService).sendCode("cool@test.com", "SIGNUP", null);

        mockMvc.perform(post("/api/auth/email/send")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"cool@test.com\",\"purpose\":\"SIGNUP\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.data").value("인증번호는 1분 후에 다시 요청할 수 있습니다."));

        doThrow(new IllegalStateException("인증 메일 발송에 실패했습니다."))
                .when(emailVerificationService).sendCode("err@test.com", "SIGNUP", null);

        mockMvc.perform(post("/api/auth/email/send")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"err@test.com\",\"purpose\":\"SIGNUP\"}"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.status").value(500))
                .andExpect(jsonPath("$.data").value("인증 메일 발송에 실패했습니다."));
    }

    @Test
    void 회원가입_화면은_인증번호영역_초기숨김과_개인정보동의를_렌더링하고_비밀번호확인_동의누락_409충돌을_처리한다() throws Exception {
        mockMvc.perform(get("/auth/joinForm"))
                .andExpect(status().isOk())
                .andExpect(view().name("user/joinForm"))
                .andExpect(content().string(Matchers.containsString("id=\"password-confirm\"")))
                .andExpect(content().string(Matchers.containsString("특수문자를 포함한 8~60자")))
                .andExpect(content().string(Matchers.containsString("id=\"email-local\"")))
                .andExpect(content().string(Matchers.containsString("id=\"email-domain-select\"")))
                .andExpect(content().string(Matchers.containsString("naver.com")))
                .andExpect(content().string(Matchers.containsString("직접입력")))
                .andExpect(content().string(Matchers.containsString("이메일 확인")))
                .andExpect(content().string(Matchers.containsString("class=\"form-group d-none\" id=\"email-verify-group\"")))
                .andExpect(content().string(Matchers.containsString("id=\"privacy-consent\"")));

        mockMvc.perform(post("/auth/joinProc")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"user01\",\"password\":\"pass1234\",\"confirmPassword\":\"diff1234\",\"email\":\"a@test.com\",\"verificationCode\":\"123456\",\"privacyAgreed\":true}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.data").value("비밀번호가 일치하지 않습니다."));

        mockMvc.perform(post("/auth/joinProc")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"user01\",\"password\":\"pass1234\",\"confirmPassword\":\"pass1234\",\"email\":\"a@test.com\",\"verificationCode\":\"123456\",\"privacyAgreed\":false}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.data").value("개인정보 수집·이용에 동의해주세요."));
        verify(emailVerificationService, never()).registerWithVerifiedEmail(any(), any());

        // DB UNIQUE 제약 동시성 충돌(DataIntegrityViolationException) 시 내부 SQL 대신 409 Conflict 반환 검증
        doThrow(new DataIntegrityViolationException("Duplicate entry 'dup@test.com' for key 'uk_user_email'"))
                .when(emailVerificationService).registerWithVerifiedEmail(any(), any());
        mockMvc.perform(post("/auth/joinProc")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"user01\",\"password\":\"pass1234\",\"confirmPassword\":\"pass1234\",\"email\":\"dup@test.com\",\"verificationCode\":\"123456\",\"privacyAgreed\":true}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.data").value("이미 사용 중인 정보(아이디·이메일 등)입니다. 다시 확인해주세요."));
    }

    @Test
    void 아이디_중복확인_API와_이메일변경_인증_권한검증이_정상_동작한다() throws Exception {
        when(userService.isUsernameAvailable("ti0918")).thenReturn(false);
        mockMvc.perform(get("/api/auth/check-username").param("username", "ti0918"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.available").value(false))
                .andExpect(jsonPath("$.data.message").value("이미 존재하는 아이디입니다. 다른 아이디를 입력해주세요."));

        when(userService.isUsernameAvailable("fresh01")).thenReturn(true);
        mockMvc.perform(get("/api/auth/check-username").param("username", "fresh01"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.available").value(true));

        // 비로그인 사용자의 CHANGE_EMAIL 요청은 403 차단
        mockMvc.perform(post("/api/auth/email/send")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"new@test.com\",\"purpose\":\"CHANGE_EMAIL\"}"))
                .andExpect(status().isForbidden());

        // 로그인 사용자가 현재 이메일과 동일한 주소로 변경 인증 요청 시 400 차단
        User loginUser = User.builder().id(1).username("user01").email("me@test.com").role(RoleType.USER).build();
        PrincipalDetail principal = new PrincipalDetail(loginUser);
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(
                HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY,
                new SecurityContextImpl(new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()))
        );

        mockMvc.perform(post("/api/auth/email/send")
                        .session(session)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"ME@test.com\",\"purpose\":\"CHANGE_EMAIL\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.data").value("현재 등록된 이메일과 동일합니다."));

        // 이미 로그인한 사용자가 뒤로가기 등으로 인증 화면에 접근하면 홈(/)으로 리다이렉트
        mockMvc.perform(get("/auth/loginForm").session(session))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/"));
        mockMvc.perform(get("/auth/joinForm").session(session))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/"));
        mockMvc.perform(get("/auth/resetPasswordForm").session(session))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/"));

        // 비로그인 상태 인증 화면은 뒤로가기 캐시 방지 헤더를 포함해 정상 렌더링
        mockMvc.perform(get("/auth/loginForm"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", Matchers.containsString("no-store")));
    }

    @Test
    void 회원정보_개인정보수정_이메일변경_화면과_현재이메일_발송보안이_정상_동작한다() throws Exception {
        User general = User.builder()
                .id(1)
                .username("user01")
                .nickname("코코유저")
                .email("real@test.com")
                .role(RoleType.USER)
                .build();
        PrincipalDetail principal = new PrincipalDetail(general);
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(
                HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY,
                new SecurityContextImpl(new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()))
        );

        // 1) 회원정보 조회 화면: 프로필 정보·가입일자·계정 정보·개인정보 수정·회원탈퇴 표시, 수정 버튼 없음
        mockMvc.perform(get("/user/updateForm").session(session))
                .andExpect(status().isOk())
                .andExpect(view().name("user/updateForm"))
                .andExpect(content().string(Matchers.containsString("프로필 정보")))
                .andExpect(content().string(Matchers.containsString("가입일자")))
                .andExpect(content().string(Matchers.containsString("계정 정보")))
                .andExpect(content().string(Matchers.containsString("개인정보 수정")))
                .andExpect(content().string(Matchers.not(Matchers.containsString("btn-update"))));

        // 2) 개인정보 수정 화면: 6개월 제한 안내 · 이메일 변경 · 비밀번호 변경 · 현재 비밀번호 확인 표시
        mockMvc.perform(get("/user/editForm").session(session))
                .andExpect(status().isOk())
                .andExpect(view().name("user/editForm"))
                .andExpect(content().string(Matchers.containsString("6개월에 1회 변경 가능")))
                .andExpect(content().string(Matchers.containsString("/user/emailForm")))
                .andExpect(content().string(Matchers.containsString("/user/passwordForm")))
                .andExpect(content().string(Matchers.containsString("edit-current-password")));

        // 3) 이메일 변경 4단계 화면
        mockMvc.perform(get("/user/emailForm").session(session))
                .andExpect(status().isOk())
                .andExpect(view().name("user/emailForm"))
                .andExpect(content().string(Matchers.containsString("1. 본인확인")))
                .andExpect(content().string(Matchers.containsString("2. 현재 이메일 인증")))
                .andExpect(content().string(Matchers.containsString("3. 새 이메일 입력")))
                .andExpect(content().string(Matchers.containsString("4. 새 이메일 인증")));

        // 4) CURRENT_EMAIL 발송은 클라이언트 위조 이메일을 무시하고 세션 유저 등록 이메일(real@test.com)로만 발송
        mockMvc.perform(post("/api/auth/email/send")
                        .session(session)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"spoofed@evil.com\",\"purpose\":\"CURRENT_EMAIL\"}"))
                .andExpect(status().isOk());
        verify(emailVerificationService).sendCode(eq("real@test.com"), eq("CURRENT_EMAIL"), isNull());

        // 5) 비로그인 사용자는 이메일 변경 API 접근 불가
        mockMvc.perform(post("/api/user/verify-password")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"12345678\"}"))
                .andExpect(status().is3xxRedirection());
        mockMvc.perform(put("/api/user/email")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().is3xxRedirection());

        // 6) 소셜 회원은 이메일 변경 화면 접근 시 개인정보 수정 화면으로 리다이렉트
        User kakao = User.builder().id(2).username("kakao_1").oauth("kakao").email("k@kakao.local").role(RoleType.USER).build();
        PrincipalDetail kakaoPrincipal = new PrincipalDetail(kakao);
        MockHttpSession kakaoSession = new MockHttpSession();
        kakaoSession.setAttribute(
                HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY,
                new SecurityContextImpl(new UsernamePasswordAuthenticationToken(kakaoPrincipal, null, kakaoPrincipal.getAuthorities()))
        );
        mockMvc.perform(get("/user/emailForm").session(kakaoSession))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/user/editForm"));
    }
}
