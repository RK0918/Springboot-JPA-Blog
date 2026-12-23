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
import static org.assertj.core.api.Assertions.assertThatThrownBy;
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

    @Test
    void 회원가입시_이미_사용중인_닉네임이면_예외가_발생한다() {
        User req = User.builder()
                .username("newuser")
                .nickname("중복닉네임")
                .password("1234")
                .email("n@test.com")
                .build();
        when(encoder.encode("1234")).thenReturn("hashed");
        when(userRepository.existsByNickname("중복닉네임")).thenReturn(true);

        assertThatThrownBy(() -> userService.회원가입(req))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("이미 사용 중인 닉네임입니다.");
        verify(userRepository, never()).save(any());
    }

    @Test
    void 회원수정시_타인의_닉네임과_중복되면_예외가_발생한다() {
        User origin = User.builder()
                .id(1)
                .username("user1")
                .nickname("내닉네임")
                .password("oldHash")
                .email("u@test.com")
                .build();
        User req = User.builder()
                .id(1)
                .nickname("남의닉네임")
                .build();
        when(userRepository.findById(1)).thenReturn(Optional.of(origin));
        when(userRepository.existsByNicknameAndIdNot("남의닉네임", 1)).thenReturn(true);

        assertThatThrownBy(() -> userService.회원수정(req))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("이미 사용 중인 닉네임입니다.");
        assertThat(origin.getNickname()).isEqualTo("내닉네임");
    }

    @Test
    void 카카오_신규가입_기본닉네임은_실명대신_익명_코코미_형식으로_생성되며_중복시_전체ID로_회피한다() {
        when(userRepository.existsByNickname("코코미_5678")).thenReturn(false);
        assertThat(userService.카카오기본닉네임생성("12345678")).isEqualTo("코코미_5678");

        when(userRepository.existsByNickname("코코미_9999")).thenReturn(true);
        assertThat(userService.카카오기본닉네임생성("100009999")).isEqualTo("코코미_100009999");
    }
}
