package com.example.my_blog.service;

import com.example.my_blog.model.User;
import com.example.my_blog.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UserNicknameAndUpdateTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private BCryptPasswordEncoder encoder;

    @InjectMocks
    private UserService userService;

    @Test
    void 카카오_기존회원_닉네임이_없어도_이메일이_노출되지_않고_마스킹된다() {
        User legacyKakao = User.builder()
                .id(5)
                .username("secret@naver.com_987654321")
                .nickname(null)
                .oauth("kakao")
                .build();

        assertThat(legacyKakao.getDisplayName()).isEqualTo("카카오유저_4321");
        assertThat(legacyKakao.getDisplayName()).doesNotContain("secret@naver.com");
    }

    @Test
    void 카카오_회원도_닉네임은_자유롭게_수정되고_비밀번호는_변경되지_않는다() {
        User origin = User.builder()
                .id(2)
                .username("kakao_123456")
                .nickname("초기닉네임")
                .password("encodedCosKey")
                .email("a@kakao.com")
                .oauth("kakao")
                .build();
        User req = User.builder()
                .id(2)
                .nickname("새블로그닉네임")
                .password("hackAttempt")
                .email("a@kakao.com")
                .build();
        when(userRepository.findById(2)).thenReturn(Optional.of(origin));

        User updated = userService.회원수정(req);

        assertThat(updated.getNickname()).isEqualTo("새블로그닉네임");
        assertThat(updated.getPassword()).isEqualTo("encodedCosKey");
        verify(encoder, never()).encode(anyString());
    }

    @Test
    void 일반_회원은_비밀번호를_비워두면_기존_비밀번호를_유지한채_닉네임만_수정된다() {
        User origin = User.builder()
                .id(1)
                .username("user1")
                .nickname("구닉네임")
                .password("oldHash")
                .email("u@test.com")
                .oauth(null)
                .build();
        User req = User.builder()
                .id(1)
                .nickname("신닉네임")
                .password("")
                .email("u@test.com")
                .build();
        when(userRepository.findById(1)).thenReturn(Optional.of(origin));

        User updated = userService.회원수정(req);

        assertThat(updated.getNickname()).isEqualTo("신닉네임");
        assertThat(updated.getPassword()).isEqualTo("oldHash");
        verify(encoder, never()).encode(anyString());
    }
}
