package com.example.my_blog.controller.api;

import com.example.my_blog.dto.EmailSendRequestDto;
import com.example.my_blog.dto.EmailVerifyRequestDto;
import com.example.my_blog.dto.PasswordResetRequestDto;
import com.example.my_blog.dto.ResponseDto;
import com.example.my_blog.service.EmailVerificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 이메일 인증번호 발송·검증 및 비밀번호 재설정(잠금 해제) REST API.
 * 향후 Next.js 프론트엔드에서도 동일 경로·계약 그대로 재사용한다.
 */
@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class EmailAuthApiController {

    private final EmailVerificationService emailVerificationService;

    @PostMapping("/email/send")
    public ResponseDto<String> sendCode(@RequestBody EmailSendRequestDto dto) {
        emailVerificationService.sendCode(dto.getEmail(), dto.getPurpose(), dto.getUsername());
        return new ResponseDto<>(HttpStatus.OK.value(), "인증번호가 이메일로 발송되었습니다. (5분간 유효)");
    }

    @PostMapping("/email/verify")
    public ResponseDto<String> verifyCode(@RequestBody EmailVerifyRequestDto dto) {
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
