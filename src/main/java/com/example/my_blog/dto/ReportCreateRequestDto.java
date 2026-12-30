package com.example.my_blog.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ReportCreateRequestDto {
    private String targetType; // BOARD, REPLY, MESSAGE
    private int targetId;
    private String reason;     // SPAM, ABUSE, OBSCENE, PRIVACY, ETC
    private String detail;     // 선택 상세 사유 (ETC 선택 시 필수, 최대 300자)
}
