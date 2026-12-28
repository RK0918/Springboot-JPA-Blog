package com.example.my_blog.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class EmailChangeRequestDto {
    private String currentPassword;
    private String currentEmailCode;
    private String newEmail;
    private String newEmailCode;
}
