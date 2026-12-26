package com.example.my_blog.service;

import com.example.my_blog.util.ViewCountGuard;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.assertj.core.api.Assertions.assertThat;

class ViewCountGuardTest {

    private final ViewCountGuard guard = new ViewCountGuard();

    @Test
    void 최초_조회시_true를_반환하고_HttpOnly_쿠키를_발급하며_중복_조회시_false를_반환한다() {
        MockHttpServletRequest firstReq = new MockHttpServletRequest();
        firstReq.addHeader("X-Forwarded-Proto", "https");
        MockHttpServletResponse firstRes = new MockHttpServletResponse();

        assertThat(guard.markAndCheckShouldIncrease(42, firstReq, firstRes)).isTrue();
        String setCookie = firstRes.getHeader(HttpHeaders.SET_COOKIE);
        assertThat(setCookie)
                .contains("cocomi_viewed=42")
                .contains("HttpOnly")
                .contains("Secure")
                .contains("SameSite=Lax")
                .contains("Max-Age=86400");

        // 같은 게시글 재조회 → false (쿠키 재발급 없음)
        MockHttpServletRequest repeatReq = new MockHttpServletRequest();
        repeatReq.setCookies(new Cookie(ViewCountGuard.COOKIE_NAME, "42"));
        MockHttpServletResponse repeatRes = new MockHttpServletResponse();

        assertThat(guard.markAndCheckShouldIncrease(42, repeatReq, repeatRes)).isFalse();
        assertThat(repeatRes.getHeader(HttpHeaders.SET_COOKIE)).isNull();

        // 다른 게시글(99) 조회 → true & 기존 42 유지하며 42-99로 누적
        MockHttpServletRequest otherReq = new MockHttpServletRequest();
        otherReq.setCookies(new Cookie(ViewCountGuard.COOKIE_NAME, "42"));
        MockHttpServletResponse otherRes = new MockHttpServletResponse();

        assertThat(guard.markAndCheckShouldIncrease(99, otherReq, otherRes)).isTrue();
        assertThat(otherRes.getHeader(HttpHeaders.SET_COOKIE)).contains("cocomi_viewed=42-99");
    }

    @Test
    void 조작된_쿠키값이_들어와도_숫자_토큰만_안전하게_파싱한다() {
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.setCookies(new Cookie(ViewCountGuard.COOKIE_NAME, "abc-10-../etc-20"));
        MockHttpServletResponse res = new MockHttpServletResponse();

        assertThat(guard.markAndCheckShouldIncrease(10, req, res)).isFalse();
        assertThat(guard.markAndCheckShouldIncrease(30, req, res)).isTrue();
        assertThat(res.getHeader(HttpHeaders.SET_COOKIE)).contains("cocomi_viewed=10-20-30");
    }
}
