package com.example.my_blog.controller;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class UserControllerKakaoCancelTest {

    @Test
    void 카카오_로그인_취소나_코드누락시_에러없이_로그인화면으로_리다이렉트한다() {
        UserController controller = new UserController(null, null, null);

        assertThat(controller.kakaoCallback(null, "access_denied", null, null))
                .isEqualTo("redirect:/auth/loginForm");
        assertThat(controller.kakaoCallback("", null, null, null))
                .isEqualTo("redirect:/auth/loginForm");
    }
}
