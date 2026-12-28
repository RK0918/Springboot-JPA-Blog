package com.example.my_blog.config.auth;

import com.example.my_blog.service.UserService;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.authentication.SimpleUrlAuthenticationFailureHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;

@Component
@RequiredArgsConstructor
public class LoginFailureHandler extends SimpleUrlAuthenticationFailureHandler {

    private final UserService userService;

    @Override
    public void onAuthenticationFailure(
            HttpServletRequest request,
            HttpServletResponse response,
            AuthenticationException exception) throws IOException, ServletException {
        String targetUrl = "/auth/loginForm?error=bad";

        if (exception instanceof LockedException) {
            targetUrl = "/auth/loginForm?error=locked";
        } else if (exception instanceof BadCredentialsException) {
            String username = request.getParameter("username");
            if (username != null && !username.isBlank()) {
                int attempts = userService.recordLoginFailure(username);
                if (attempts >= UserService.MAX_LOGIN_FAILURES) {
                    targetUrl = "/auth/loginForm?error=locked";
                } else if (attempts > 0) {
                    targetUrl = "/auth/loginForm?error=bad&attempts=" + attempts;
                }
            }
        }

        // 싱글톤 핸들러의 공유 상태(defaultFailureUrl) 변경 대신 요청별 직접 리다이렉트로 스레드 안전성 보장
        getRedirectStrategy().sendRedirect(request, response, targetUrl);
    }
}
