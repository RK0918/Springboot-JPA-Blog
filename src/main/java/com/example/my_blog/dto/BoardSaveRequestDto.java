package com.example.my_blog.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BoardSaveRequestDto {
    private String title;
    private String content;
    private Integer categoryId;
    private String noticeType;
}
