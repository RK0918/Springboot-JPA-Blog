package com.example.my_blog.controller.api;

import com.example.my_blog.dto.MediaPresignRequestDto;
import com.example.my_blog.dto.MediaPresignResponseDto;
import com.example.my_blog.dto.ResponseDto;
import com.example.my_blog.service.MediaStorageService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class MediaApiController {

    private final MediaStorageService mediaStorageService;

    // 로그인 사용자만 Cloudflare R2 직통 업로드용 Presigned PUT URL 발급 가능
    @PostMapping("/api/media/presign")
    public ResponseDto<MediaPresignResponseDto> createPresignedUrl(@RequestBody MediaPresignRequestDto request) {
        MediaPresignResponseDto result = mediaStorageService.createPresignedUpload(request);
        return new ResponseDto<>(HttpStatus.OK.value(), result);
    }
}
