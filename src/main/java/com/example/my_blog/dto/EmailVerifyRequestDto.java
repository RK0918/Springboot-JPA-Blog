package com.example.my_blog.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class EmailVerifyRequestDto {
    private String email;
    private String purpose; // SIGNUP | RESET_PASSWORD
    private String code;
}
