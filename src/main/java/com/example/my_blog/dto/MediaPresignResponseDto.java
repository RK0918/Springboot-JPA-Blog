package com.example.my_blog.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class MediaPresignResponseDto {
    private String uploadUrl;
    private String publicUrl;
    private String contentType;
    private String mediaType;
}
