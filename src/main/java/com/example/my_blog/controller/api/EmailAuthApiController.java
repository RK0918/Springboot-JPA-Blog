package com.example.my_blog.controller.api;

import com.example.my_blog.config.auth.PrincipalDetail;
import com.example.my_blog.dto.EmailSendRequestDto;
import com.example.my_blog.dto.EmailVerifyRequestDto;
import com.example.my_blog.dto.PasswordResetRequestDto;
import com.example.my_blog.dto.ResponseDto;
import com.example.my_blog.service.EmailVerificationService;
import com.example.my_blog.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 아이디 중복확인, 이메일 인증번호 발송·검증 및 비밀번호 재설정(잠금 해제) REST API.
 * 향후 Next.js 프론트엔드에서도 동일 경로·계약 그대로 재사용한다.
 */
@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class EmailAuthApiController {

    private final EmailVerificationService emailVerificationService;
    private final UserService userService;

    @GetMapping("/check-username")
    public ResponseDto<Map<String, Object>> checkUsername(@RequestParam String username) {
        boolean available = userService.isUsernameAvailable(username);
        String message = available
                ? "사용 가능한 아이디입니다."
                : "이미 존재하는 아이디입니다. 다른 아이디를 입력해주세요.";
        return new ResponseDto<>(HttpStatus.OK.value(), Map.of("available", available, "message", message));
    }

    @PostMapping("/email/send")
    public ResponseDto<String> sendCode(
            @RequestBody EmailSendRequestDto dto,
            @AuthenticationPrincipal PrincipalDetail principal) {
        if (EmailVerificationService.PURPOSE_CHANGE_EMAIL.equals(dto.getPurpose())) {
            if (principal == null) {
                throw new AccessDeniedException("로그인이 필요합니다.");
            }
            String currentEmail = principal.getUser().getEmail();
            if (currentEmail != null && dto.getEmail() != null
                    && currentEmail.trim().equalsIgnoreCase(dto.getEmail().trim())) {
                throw new IllegalArgumentException("현재 등록된 이메일과 동일합니다.");
            }
        }
        emailVerificationService.sendCode(dto.getEmail(), dto.getPurpose(), dto.getUsername());
        return new ResponseDto<>(HttpStatus.OK.value(), "인증번호가 이메일로 발송되었습니다. (5분간 유효)");
    }

    @PostMapping("/email/verify")
    public ResponseDto<String> verifyCode(
            @RequestBody EmailVerifyRequestDto dto,
            @AuthenticationPrincipal PrincipalDetail principal) {
        if (EmailVerificationService.PURPOSE_CHANGE_EMAIL.equals(dto.getPurpose()) && principal == null) {
            throw new AccessDeniedException("로그인이 필요합니다.");
        }
        emailVerificationService.verifyCode(dto.getEmail(), dto.getPurpose(), dto.getCode());
        return new ResponseDto<>(HttpStatus.OK.value(), "이메일 인증이 완료되었습니다.");
    }

    @PostMapping("/password/reset")
    public ResponseDto<String> resetPassword(@RequestBody PasswordResetRequestDto dto) {
        emailVerificationService.resetPasswordWithVerifiedEmail(
                dto.getUsername(),
                dto.getEmail(),
                dto.getCode(),
                dto.getNewPassword(),
                dto.getConfirmPassword()
        );
        return new ResponseDto<>(HttpStatus.OK.value(), "비밀번호가 변경되었으며 계정 잠금이 해제되었습니다.");
    }
}
