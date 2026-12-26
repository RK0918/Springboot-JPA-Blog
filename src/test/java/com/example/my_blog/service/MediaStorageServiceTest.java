package com.example.my_blog.service;

import com.example.my_blog.dto.MediaPresignRequestDto;
import com.example.my_blog.dto.MediaPresignResponseDto;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MediaStorageServiceTest {

    private MediaStorageService configuredService() {
        // 버킷명이 실수로 끝에 붙은 R2 엔드포인트도 자동 정규화되는지 함께 검증
        return new MediaStorageService(
                "https://test-account.r2.cloudflarestorage.com/cocomi-media/",
                "test-access-key",
                "test-secret-key",
                "cocomi-media",
                "https://pub-test.r2.dev/"
        );
    }

    @Test
    void GIF_WebP_영상에_대해_R2_호환_Presigned_PUT_URL을_정상_발급한다() {
        MediaStorageService service = configuredService();
        try {
            MediaPresignResponseDto gif = service.createPresignedUpload(
                    new MediaPresignRequestDto("funny.gif", "image/gif", 4 * 1024 * 1024));
            assertThat(gif.getMediaType()).isEqualTo("image");
            assertThat(gif.getContentType()).isEqualTo("image/gif");
            assertThat(gif.getPublicUrl()).startsWith("https://pub-test.r2.dev/uploads/").endsWith(".gif");
            assertThat(gif.getUploadUrl())
                    .startsWith("https://test-account.r2.cloudflarestorage.com/cocomi-media/uploads/")
                    .doesNotContain("/cocomi-media/cocomi-media/")
                    .contains("X-Amz-Signature=")
                    .doesNotContain("x-amz-checksum-crc32")
                    .doesNotContain("content-length");

            // 일부 브라우저가 WebP/MOV의 MIME을 비우거나 octet-stream으로 보낼 때 확장자 폴백 검증
            MediaPresignResponseDto webp = service.createPresignedUpload(
                    new MediaPresignRequestDto("anim.webp", "application/octet-stream", 2 * 1024 * 1024));
            assertThat(webp.getMediaType()).isEqualTo("image");
            assertThat(webp.getContentType()).isEqualTo("image/webp");
            assertThat(webp.getPublicUrl()).endsWith(".webp");

            MediaPresignResponseDto mp4 = service.createPresignedUpload(
                    new MediaPresignRequestDto("clip.mp4", "video/mp4", 25 * 1024 * 1024));
            assertThat(mp4.getMediaType()).isEqualTo("video");
            assertThat(mp4.getContentType()).isEqualTo("video/mp4");
            assertThat(mp4.getPublicUrl()).endsWith(".mp4");

            MediaPresignResponseDto mov = service.createPresignedUpload(
                    new MediaPresignRequestDto("iphone.MOV", "", 15 * 1024 * 1024));
            assertThat(mov.getMediaType()).isEqualTo("video");
            assertThat(mov.getContentType()).isEqualTo("video/quicktime");
            assertThat(mov.getPublicUrl()).endsWith(".mov");
        } finally {
            service.close();
        }
    }

    @Test
    void SVG나_HTML등_허용되지_않은_파일_형식은_차단한다() {
        MediaStorageService service = configuredService();
        try {
            assertThatThrownBy(() -> service.createPresignedUpload(
                    new MediaPresignRequestDto("xss.svg", "image/svg+xml", 1024)))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("지원하지 않는 파일 형식");

            assertThatThrownBy(() -> service.createPresignedUpload(
                    new MediaPresignRequestDto("evil.html", "text/html", 512)))
                    .isInstanceOf(IllegalArgumentException.class);
        } finally {
            service.close();
        }
    }

    @Test
    void 이미지_10MB_초과나_영상_30MB_초과_또는_0바이트는_차단한다() {
        MediaStorageService service = configuredService();
        try {
            assertThatThrownBy(() -> service.createPresignedUpload(
                    new MediaPresignRequestDto("huge.gif", "image/gif", MediaStorageService.MAX_IMAGE_BYTES + 1)))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("10MB");

            assertThatThrownBy(() -> service.createPresignedUpload(
                    new MediaPresignRequestDto("huge.mp4", "video/mp4", MediaStorageService.MAX_VIDEO_BYTES + 1)))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("30MB");

            assertThatThrownBy(() -> service.createPresignedUpload(
                    new MediaPresignRequestDto("empty.png", "image/png", 0)))
                    .isInstanceOf(IllegalArgumentException.class);
        } finally {
            service.close();
        }
    }

    @Test
    void R2_환경변수가_미설정이면_명확한_안내_예외를_던진다() {
        MediaStorageService unconfigured = new MediaStorageService("", "", "", "cocomi-media", "");
        assertThatThrownBy(() -> unconfigured.createPresignedUpload(
                new MediaPresignRequestDto("a.png", "image/png", 1024)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("R2");
    }
}
