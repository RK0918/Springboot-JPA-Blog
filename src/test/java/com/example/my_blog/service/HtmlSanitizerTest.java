package com.example.my_blog.service;

import com.example.my_blog.util.HtmlSanitizer;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class HtmlSanitizerTest {

    @Test
    void 스크립트_이벤트핸들러_자바스크립트URL_SVG데이터URI등_XSS_공격페이로드를_제거한다() {
        String malicious = "<p>정상 텍스트</p>"
                + "<script>alert('xss')</script>"
                + "<img src=\"https://pub-test.r2.dev/a.png\" onerror=\"alert(1)\">"
                + "<img src=\"data:image/svg+xml;base64,PHN2Zy8+\">"
                + "<a href=\"javascript:alert(2)\" onclick=\"steal()\">클릭</a>"
                + "<iframe src=\"https://evil.example\"></iframe>"
                + "<span style=\"color: rgb(230, 0, 0); background: url(javascript:alert(3)); position: fixed;\">강조</span>";

        String cleaned = HtmlSanitizer.sanitize(malicious);

        assertThat(cleaned).contains("정상 텍스트");
        assertThat(cleaned).contains("https://pub-test.r2.dev/a.png");
        assertThat(cleaned).contains("color: rgb(230, 0, 0)");
        assertThat(cleaned).doesNotContain("<script");
        assertThat(cleaned).doesNotContain("onerror");
        assertThat(cleaned).doesNotContain("onclick");
        assertThat(cleaned).doesNotContain("javascript:");
        assertThat(cleaned).doesNotContain("<iframe");
        assertThat(cleaned).doesNotContain("svg+xml");
        assertThat(cleaned).doesNotContain("position: fixed");
    }

    @Test
    void Quill서식과_R2이미지_GIF_WebP_영상태그와_기존Base64래스터이미지는_정상_보존된다() {
        String safe = "<p class=\"ql-align-center\"><span class=\"ql-size-large\" style=\"color: #2563eb; background-color: #eff6ff;\">제목</span></p>"
                + "<blockquote><p>인용구</p></blockquote>"
                + "<p><a href=\"https://cocomi.cloud\" target=\"_blank\">링크</a></p>"
                + "<p><img src=\"https://pub-test.r2.dev/uploads/2026/12/a.gif\"></p>"
                + "<p><img src=\"data:image/jpeg;base64,/9j/4AAQSkZJRg==\"></p>"
                + "<video src=\"https://pub-test.r2.dev/uploads/2026/12/clip.mp4\" controls playsinline preload=\"metadata\" class=\"cocomi-video-embed\"></video>";

        String cleaned = HtmlSanitizer.sanitize(safe);

        assertThat(cleaned).contains("ql-align-center");
        assertThat(cleaned).contains("ql-size-large");
        assertThat(cleaned).contains("color: #2563eb");
        assertThat(cleaned).contains("background-color: #eff6ff");
        assertThat(cleaned).contains("rel=\"noopener noreferrer\"");
        assertThat(cleaned).contains("https://pub-test.r2.dev/uploads/2026/12/a.gif");
        assertThat(cleaned).contains("data:image/jpeg;base64,/9j/4AAQSkZJRg==");
        assertThat(cleaned).contains("<video");
        assertThat(cleaned).contains("https://pub-test.r2.dev/uploads/2026/12/clip.mp4");
        assertThat(cleaned).contains("controls");
        assertThat(cleaned).contains("playsinline");
    }

    @Test
    void null이나_빈문자열도_NPE없이_빈문자열을_반환한다() {
        assertThat(HtmlSanitizer.sanitize(null)).isEmpty();
        assertThat(HtmlSanitizer.sanitize("   ")).isEmpty();
    }

    @Test
    void 공식_유튜브_임베드_iframe만_안전한_속성으로_보존하고_변조되거나_외부_도메인_iframe은_차단한다() {
        String mixed = "<p>영상 공유</p>"
                + "<iframe src=\"https://www.youtube.com/embed/dQw4w9WgXcQ\" onload=\"alert(1)\"></iframe>"
                + "<iframe src=\"https://www.youtube-nocookie.com/embed/abcDEF_12-9?start=95\"></iframe>"
                + "<iframe src=\"https://evil.example/embed/dQw4w9WgXcQ\"></iframe>"
                + "<iframe src=\"http://www.youtube.com/embed/dQw4w9WgXcQ\"></iframe>"
                + "<iframe src=\"https://www.youtube.com/embed/short\"></iframe>"
                + "<iframe src=\"https://www.youtube.com/embed/dQw4w9WgXcQ?autoplay=1&evil=1\"></iframe>";

        String cleaned = HtmlSanitizer.sanitize(mixed);

        assertThat(cleaned).contains("https://www.youtube.com/embed/dQw4w9WgXcQ");
        assertThat(cleaned).contains("https://www.youtube.com/embed/abcDEF_12-9?start=95");
        assertThat(cleaned).contains("class=\"cocomi-youtube-embed\"");
        assertThat(cleaned).contains("referrerpolicy=\"strict-origin-when-cross-origin\"");
        assertThat(cleaned).contains("loading=\"lazy\"");
        assertThat(cleaned).contains("allowfullscreen");
        assertThat(cleaned).doesNotContain("onload");
        assertThat(cleaned).doesNotContain("evil.example");
        assertThat(cleaned).doesNotContain("http://www.youtube.com");
        assertThat(cleaned).doesNotContain("/embed/short");
        assertThat(cleaned).doesNotContain("autoplay=1");
    }
}
