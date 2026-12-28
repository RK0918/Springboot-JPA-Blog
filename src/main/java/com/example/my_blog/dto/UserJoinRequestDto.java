package com.example.my_blog.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class UserJoinRequestDto {
    private String username;
    private String password;
    private String confirmPassword;
    private String email;
    private String nickname;
    private String verificationCode;
    private boolean privacyAgreed;
}
