package com.example.my_blog.util;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * 쿠키 기반 24시간 게시글 조회수 중복 증가 방지기.
 * RFC 6265 호환 형식(숫자와 '-' 구분자만 사용)으로 Tomcat 10 및 Next.js API 응답 양쪽에서 안전하게 동작한다.
 */
@Component
public class ViewCountGuard {

    public static final String COOKIE_NAME = "cocomi_viewed";
    private static final int MAX_TRACKED_IDS = 100;
    private static final Duration COOKIE_TTL = Duration.ofHours(24);

    /**
     * 해당 게시글을 아직 조회하지 않았으면 쿠키에 기록하고 true를 반환한다.
     * 이미 24시간 내에 조회한 게시글이면 false를 반환해 조회수 중복 증가를 막는다.
     */
    public boolean markAndCheckShouldIncrease(int boardId, HttpServletRequest request, HttpServletResponse response) {
        if (request == null || response == null) {
            return true;
        }

        String idToken = String.valueOf(boardId);
        Set<String> viewedIds = parseCookieIds(request.getCookies());
        if (viewedIds.contains(idToken)) {
            return false;
        }

        // 쿠키 크기(4KB) 초과를 막기 위해 최근 조회 100건만 FIFO로 유지
        Deque<String> bounded = new ArrayDeque<>(viewedIds);
        bounded.addLast(idToken);
        while (bounded.size() > MAX_TRACKED_IDS) {
            bounded.removeFirst();
        }

        boolean secure = request.isSecure() || "https".equalsIgnoreCase(request.getHeader("X-Forwarded-Proto"));
        ResponseCookie cookie = ResponseCookie.from(COOKIE_NAME, String.join("-", bounded))
                .path("/")
                .maxAge(COOKIE_TTL)
                .httpOnly(true)
                .secure(secure)
                .sameSite("Lax")
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
        return true;
    }

    private Set<String> parseCookieIds(Cookie[] cookies) {
        Set<String> result = new LinkedHashSet<>();
        if (cookies == null) {
            return result;
        }
        for (Cookie cookie : cookies) {
            if (!COOKIE_NAME.equals(cookie.getName()) || cookie.getValue() == null || cookie.getValue().isBlank()) {
                continue;
            }
            for (String token : cookie.getValue().split("-")) {
                if (token.matches("\\d+")) {
                    result.add(token);
                }
            }
            break;
        }
        return result;
    }
}
