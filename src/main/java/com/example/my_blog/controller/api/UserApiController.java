package com.example.my_blog.controller.api;

import com.example.my_blog.config.auth.PrincipalDetail;
import com.example.my_blog.dto.PasswordChangeRequestDto;
import com.example.my_blog.dto.ResponseDto;
import com.example.my_blog.dto.UserJoinRequestDto;
import com.example.my_blog.dto.UserProfileUpdateRequestDto;
import com.example.my_blog.dto.UserWithdrawRequestDto;
import com.example.my_blog.model.RoleType;
import com.example.my_blog.model.User;
import com.example.my_blog.service.EmailVerificationService;
import com.example.my_blog.service.UserService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.web.bind.annotation.*;

@Slf4j
@RestController
@RequiredArgsConstructor
public class UserApiController {

    private final UserService userService;
    private final EmailVerificationService emailVerificationService;
    private final SecurityContextRepository securityContextRepository;

    @PostMapping("/auth/joinProc")
    public ResponseDto<Integer> save(@RequestBody UserJoinRequestDto dto) {
        log.debug("User registration requested");

        if (dto.getConfirmPassword() == null || !dto.getConfirmPassword().equals(dto.getPassword())) {
            throw new IllegalArgumentException("비밀번호가 일치하지 않습니다.");
        }
        if (!dto.isPrivacyAgreed()) {
            throw new IllegalArgumentException("개인정보 수집·이용에 동의해주세요.");
        }

        // 일반 회원가입 API에서는 소셜 로그인 위변조를 막기 위해 oauth를 강제로 null 고정하고 이메일 인증 필수 검증
        User user = User.builder()
                .username(dto.getUsername())
                .password(dto.getPassword())
                .email(dto.getEmail())
                .nickname(dto.getNickname())
                .oauth(null)
                .role(RoleType.USER)
                .build();
        emailVerificationService.registerWithVerifiedEmail(user, dto.getVerificationCode());
        return new ResponseDto<>(HttpStatus.OK.value(), 1);
    }

    @PutMapping("/user")
    public ResponseDto<Integer> update(
            @RequestBody UserProfileUpdateRequestDto dto,
            @AuthenticationPrincipal PrincipalDetail principal,
            HttpServletRequest request,
            HttpServletResponse response) {
        // 요청 JSON의 id/username 위변조를 막기 위해 세션 로그인 유저 정보로 강제 고정
        User loginUser = principal.getUser();
        User user = User.builder()
                .id(loginUser.getId())
                .username(loginUser.getUsername())
                .nickname(dto.getNickname())
                .email(dto.getEmail())
                .password(dto.getPassword())
                .build();

        User updatedUser = emailVerificationService.updateProfileWithEmailCheck(
                user, loginUser.getEmail(), dto.getEmailVerificationCode());
        refreshSecuritySession(updatedUser, request, response);

        return new ResponseDto<>(HttpStatus.OK.value(), 1);
    }

    @PutMapping("/user/password")
    public ResponseDto<Integer> changePassword(
            @RequestBody PasswordChangeRequestDto dto,
            @AuthenticationPrincipal PrincipalDetail principal,
            HttpServletRequest request,
            HttpServletResponse response) {
        User updatedUser = userService.changePassword(
                principal.getUser().getId(),
                dto.getCurrentPassword(),
                dto.getNewPassword(),
                dto.getConfirmPassword()
        );
        refreshSecuritySession(updatedUser, request, response);

        return new ResponseDto<>(HttpStatus.OK.value(), 1);
    }

    @DeleteMapping("/user")
    public ResponseDto<Integer> withdraw(
            @RequestBody(required = false) UserWithdrawRequestDto dto,
            @AuthenticationPrincipal PrincipalDetail principal,
            HttpServletRequest request,
            HttpServletResponse response) {
        String password = (dto != null) ? dto.getPassword() : null;
        userService.withdraw(principal.getUser().getId(), password);

        // 탈퇴 직후 기존 세션과 SecurityContext를 즉시 무효화해 재접근 차단
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        new SecurityContextLogoutHandler().logout(request, response, auth);

        return new ResponseDto<>(HttpStatus.OK.value(), 1);
    }

    private void refreshSecuritySession(User updatedUser, HttpServletRequest request, HttpServletResponse response) {
        PrincipalDetail updatedPrincipal = new PrincipalDetail(updatedUser);
        Authentication authentication = new UsernamePasswordAuthenticationToken(
                updatedPrincipal, null, updatedPrincipal.getAuthorities()
        );
        SecurityContext securityContext = SecurityContextHolder.createEmptyContext();
        securityContext.setAuthentication(authentication);
        SecurityContextHolder.setContext(securityContext);
        securityContextRepository.saveContext(securityContext, request, response);
    }
}
