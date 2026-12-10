package com.example.my_blog.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class UserWithdrawRequestDto {
    // 일반 회원의 본인 재확인용 비밀번호 ( kakao 회원은 null/빈 문자열)
    private String password;

}
