package com.example.my_blog.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class PasswordResetRequestDto {
    private String username;
    private String email;
    private String code;
    private String newPassword;
    private String confirmPassword;
}
