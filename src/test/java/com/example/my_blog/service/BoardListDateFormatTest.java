package com.example.my_blog.service;

import com.example.my_blog.model.Board;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.assertj.core.api.Assertions.assertThat;

class BoardListDateFormatTest {

    // 2026-12-29 12:00:00 KST (= 03:00:00 UTC)
    private static final Instant NOW = Instant.parse("2026-12-29T03:00:00Z");

    @Test
    @DisplayName("null 또는 1분 미만·미래 시각은 빈 문자열 또는 방금 전으로 표시한다")
    void underOneMinute() {
        assertThat(Board.formatListDate(null, NOW)).isEqualTo("");
        assertThat(Board.formatListDate(Timestamp.from(NOW.plusSeconds(30)), NOW)).isEqualTo("방금 전");
        assertThat(Board.formatListDate(Timestamp.from(NOW.minusSeconds(59)), NOW)).isEqualTo("방금 전");
    }

    @Test
    @DisplayName("1분 이상 1시간 미만은 N분 전, 1시간 이상 48시간 미만은 N시간 전으로 표시한다")
    void relativeMinutesAndHoursWithin48h() {
        assertThat(Board.formatListDate(Timestamp.from(NOW.minus(1, ChronoUnit.MINUTES)), NOW)).isEqualTo("1분 전");
        assertThat(Board.formatListDate(Timestamp.from(NOW.minus(59, ChronoUnit.MINUTES)), NOW)).isEqualTo("59분 전");
        assertThat(Board.formatListDate(Timestamp.from(NOW.minus(1, ChronoUnit.HOURS)), NOW)).isEqualTo("1시간 전");
        assertThat(Board.formatListDate(Timestamp.from(NOW.minus(24, ChronoUnit.HOURS)), NOW)).isEqualTo("24시간 전");
        assertThat(Board.formatListDate(Timestamp.from(NOW.minus(47, ChronoUnit.HOURS).minus(59, ChronoUnit.MINUTES)), NOW))
                .isEqualTo("47시간 전");
    }

    @Test
    @DisplayName("48시간 이상 경과하면 시간을 생략하고 KST 기준 MM.dd만 표시한다")
    void over48HoursShowsMonthDayOnly() {
        // 정확히 48시간 전: 2026-12-27 12:00:00 KST -> 12.27
        assertThat(Board.formatListDate(Timestamp.from(NOW.minus(48, ChronoUnit.HOURS)), NOW)).isEqualTo("12.27");
        // UTC 기준 전날이지만 KST(+9) 기준 12.26인 시각(2026-12-25 16:30 UTC = 2026-12-26 01:30 KST)
        assertThat(Board.formatListDate(Timestamp.from(Instant.parse("2026-12-25T16:30:00Z")), NOW)).isEqualTo("12.26");
    }
}
