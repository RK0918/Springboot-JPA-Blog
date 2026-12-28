package com.example.my_blog.controller;

import com.example.my_blog.config.auth.PrincipalDetail;
import com.example.my_blog.model.KakaoProfile;
import com.example.my_blog.model.OAuthToken;
import com.example.my_blog.model.User;
import com.example.my_blog.service.UserService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.client.RestClient;

@Controller
@RequiredArgsConstructor
public class UserController {

    private final SecurityContextRepository securityContextRepository;
    private final AuthenticationManager authenticationManager;
    private final UserService userService;

    @Value("${cos.key}")
    private String cosKey;

    @Value("${kakao.client-id}")
    private String kakaoClientId;

    @Value("${kakao.redirect-uri}")
    private String kakaoRedirectUri;

    private String buildKakaoLoginUrl() {
        return "https://kauth.kakao.com/oauth/authorize"
                + "?response_type=code"
                + "&client_id=" + kakaoClientId
                + "&redirect_uri=" + kakaoRedirectUri;
    }

    @GetMapping("/auth/joinForm")
    public String joinForm(
            @AuthenticationPrincipal PrincipalDetail principal,
            HttpServletResponse response,
            Model model) {
        if (principal != null) {
            return "redirect:/";
        }
        preventAuthPageCache(response);
        model.addAttribute("kakaoLoginUrl", buildKakaoLoginUrl());
        return "user/joinForm";
    }

    @GetMapping("/auth/loginForm")
    public String loginForm(
            @AuthenticationPrincipal PrincipalDetail principal,
            HttpServletResponse response,
            Model model) {
        if (principal != null) {
            return "redirect:/";
        }
        preventAuthPageCache(response);
        model.addAttribute("kakaoLoginUrl", buildKakaoLoginUrl());
        return "user/loginForm";
    }

    @GetMapping("/auth/resetPasswordForm")
    public String resetPasswordForm(
            @AuthenticationPrincipal PrincipalDetail principal,
            HttpServletResponse response) {
        if (principal != null) {
            return "redirect:/";
        }
        preventAuthPageCache(response);
        return "user/resetPasswordForm";
    }

    // 로그인 직후 브라우저 뒤로가기 시 캐시된 인증 폼이 다시 열리지 않도록 캐시 차단
    private void preventAuthPageCache(HttpServletResponse response) {
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store, no-cache, must-revalidate, max-age=0");
        response.setHeader(HttpHeaders.PRAGMA, "no-cache");
    }

    @GetMapping("/auth/kakao/callback")
    public String kakaoCallback(
            @RequestParam(required = false) String code,
            @RequestParam(required = false) String error,
            HttpServletRequest request,
            HttpServletResponse response) {
        // 사용자가 카카오 로그인·동의 화면에서 '취소'를 누르거나 code 없이 접근한 경우 로그인 화면으로 안전 복귀
        if (error != null || code == null || code.isBlank()) {
            return "redirect:/auth/loginForm";
        }

        RestClient restClient = RestClient.create();

        // 1. 카카오 인가 코드로 액세스 토큰 요청
        MultiValueMap<String, String> params = new LinkedMultiValueMap<>();
        params.add("grant_type", "authorization_code");
        params.add("client_id", kakaoClientId);
        params.add("redirect_uri", kakaoRedirectUri);
        params.add("code", code);

        OAuthToken oAuthToken = restClient.post()
                .uri("https://kauth.kakao.com/oauth/token")
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(params)
                .retrieve()
                .body(OAuthToken.class);

        if (oAuthToken == null || oAuthToken.getAccess_token() == null) {
            throw new IllegalStateException("카카오 액세스 토큰 발급에 실패했습니다.");
        }

        // 2. 발급받은 액세스 토큰으로 카카오 사용자 프로필 조회
        KakaoProfile kakaoProfile = restClient.post()
                .uri("https://kapi.kakao.com/v2/user/me")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + oAuthToken.getAccess_token())
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .retrieve()
                .body(KakaoProfile.class);

        if (kakaoProfile == null || kakaoProfile.getId() == null) {
            throw new IllegalStateException("카카오 사용자 프로필 조회에 실패했습니다.");
        }

        // 카카오 프로필 실명 노출을 막기 위해 익명 기본 닉네임(코코미_XXXX) 부여 (회원정보에서 변경 가능)
        String kakaoIdStr = String.valueOf(kakaoProfile.getId());
        String kakaoNickname = userService.generateKakaoDefaultNickname(kakaoIdStr);

        String kakaoEmail = (kakaoProfile.getKakao_account() != null && kakaoProfile.getKakao_account().getEmail() != null)
                ? kakaoProfile.getKakao_account().getEmail()
                : "kakao_" + kakaoIdStr + "@kakao.local";

        // 신규 가입은 이메일이 노출되지 않는 kakao_{id} 형식을 사용하고, 기존 레거시(email_{id}) 계정도 함께 호환 조회
        String newUsername = "kakao_" + kakaoIdStr;
        String legacyUsername = kakaoEmail + "_" + kakaoIdStr;

        User originUser = userService.findByUsername(newUsername);
        if (originUser.getUsername() == null) {
            originUser = userService.findByUsername(legacyUsername);
        }

        String loginUsername;
        if (originUser.getUsername() == null) {
            User kakaoUser = User.builder()
                    .username(newUsername)
                    .nickname(kakaoNickname)
                    .password(cosKey)
                    .email(kakaoEmail)
                    .oauth("kakao")
                    .build();
            userService.register(kakaoUser);
            loginUsername = newUsername;
        } else {
            loginUsername = originUser.getUsername();
        }

        Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(loginUsername, cosKey)
        );

        // Spring Security 6: 새 컨텍스트에 인증을 담고 세션에 명시적으로 저장해야 redirect 후 로그인 유지됨
        SecurityContext securityContext = SecurityContextHolder.createEmptyContext();
        securityContext.setAuthentication(authentication);
        SecurityContextHolder.setContext(securityContext);
        securityContextRepository.saveContext(securityContext, request, response);

        return "redirect:/";
    }

    @GetMapping("/user/updateForm")
    public String updateForm() {
        return "user/updateForm";
    }

    @GetMapping("/user/editForm")
    public String editForm() {
        return "user/editForm";
    }

    @GetMapping("/user/emailForm")
    public String emailForm(@AuthenticationPrincipal PrincipalDetail principal) {
        // 소셜 로그인 회원은 비밀번호 확인·이메일 변경 화면 접근 차단
        if (principal != null && principal.getUser().getOauth() != null && !principal.getUser().getOauth().isEmpty()) {
            return "redirect:/user/editForm";
        }
        return "user/emailForm";
    }

    @GetMapping("/user/passwordForm")
    public String passwordForm(@AuthenticationPrincipal PrincipalDetail principal) {
        // 카카오 소셜 로그인 회원은 비밀번호 변경 화면 접근 차단
        if (principal != null && principal.getUser().getOauth() != null && !principal.getUser().getOauth().isEmpty()) {
            return "redirect:/user/editForm";
        }
        return "user/passwordForm";
    }

    @GetMapping("/user/withdrawForm")
    public String withdrawForm() {
        return "user/withdrawForm";
    }
}
