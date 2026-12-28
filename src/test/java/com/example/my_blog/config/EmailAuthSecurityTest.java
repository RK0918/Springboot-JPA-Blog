package com.example.my_blog.config;

import com.example.my_blog.controller.UserController;
import com.example.my_blog.controller.api.EmailAuthApiController;
import com.example.my_blog.service.EmailVerificationService;
import com.example.my_blog.service.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest({EmailAuthApiController.class, UserController.class})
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
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"user@test.com\",\"purpose\":\"SIGNUP\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(200));
        verify(emailVerificationService).sendCode("user@test.com", "SIGNUP", null);

        mockMvc.perform(post("/api/auth/email/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"user@test.com\",\"purpose\":\"SIGNUP\",\"code\":\"123456\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(200));
        verify(emailVerificationService).verifyCode("user@test.com", "SIGNUP", "123456");

        mockMvc.perform(post("/api/auth/password/reset")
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
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"cool@test.com\",\"purpose\":\"SIGNUP\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.data").value("인증번호는 1분 후에 다시 요청할 수 있습니다."));

        doThrow(new IllegalStateException("인증 메일 발송에 실패했습니다."))
                .when(emailVerificationService).sendCode("err@test.com", "SIGNUP", null);

        mockMvc.perform(post("/api/auth/email/send")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"err@test.com\",\"purpose\":\"SIGNUP\"}"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.status").value(500))
                .andExpect(jsonPath("$.data").value("인증 메일 발송에 실패했습니다."));
    }
}
