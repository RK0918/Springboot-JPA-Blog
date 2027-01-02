package com.example.my_blog.service;

import com.example.my_blog.model.User;
import com.example.my_blog.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.sql.Timestamp;
import java.time.LocalDateTime;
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

        User updated = userService.updateProfile(req);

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

        User updated = userService.updateProfile(req);

        assertThat(updated.getNickname()).isEqualTo("신닉네임");
        assertThat(updated.getPassword()).isEqualTo("oldHash");
        verify(encoder, never()).encode(anyString());
    }

    @Test
    void 회원가입시_이미_사용중인_닉네임이면_예외가_발생한다() {
        User req = User.builder()
                .username("newuser1")
                .nickname("중복닉네임")
                .password("Pass1234!")
                .email("n@test.com")
                .build();
        when(userRepository.findByUsername("newuser1")).thenReturn(Optional.empty());
        when(userRepository.existsByNickname("중복닉네임")).thenReturn(true);

        assertThatThrownBy(() -> userService.register(req))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("이미 사용 중인 닉네임입니다.");
        verify(userRepository, never()).save(any());
    }

    @Test
    void 회원가입시_아이디_4자미만_또는_비밀번호_8자미만_특수문자누락_공란이면_거부된다() {
        User blankId = User.builder().username("   ").password("Pass1234!").email("").build();
        assertThatThrownBy(() -> userService.register(blankId))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("아이디를 입력해주세요.");

        User shortId = User.builder().username("ab1").password("Pass1234!").email("").build();
        assertThatThrownBy(() -> userService.register(shortId))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("아이디는 4자 이상 입력해주세요.");

        User shortPw = User.builder().username("validid1").password("1234567").email("").build();
        when(userRepository.findByUsername("validid1")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> userService.register(shortPw))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("비밀번호는 8자 이상 입력해주세요.");

        User noSpecialPw = User.builder().username("validid1").password("abcd1234").email("a@test.com").build();
        assertThatThrownBy(() -> userService.register(noSpecialPw))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("비밀번호에는 특수문자를 1개 이상 포함해주세요.");
        verify(userRepository, never()).save(any());
    }

    @Test
    void 일반회원가입시_한글_영문단독_숫자단독_특수문자_아이디는_거부되고_카카오회원은_허용된다() {
        for (String invalid : new String[]{"ㅇㅇ12", "홍길동1", "abcdef", "123456", "abc_12"}) {
            User bad = User.builder().username(invalid).password("12345678").email("").build();
            assertThatThrownBy(() -> userService.register(bad))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessage("아이디는 영문과 숫자를 조합해서 입력해주세요. (한글·특수문자 불가)");
        }

        User kakaoUser = User.builder()
                .username("kakao_123456")
                .nickname("코코미_3456")
                .password("cosSecret1234")
                .email("kakao_123456@kakao.local")
                .oauth("kakao")
                .build();
        when(userRepository.findByUsername("kakao_123456")).thenReturn(Optional.empty());
        when(userRepository.existsByNickname("코코미_3456")).thenReturn(false);
        when(encoder.encode("cosSecret1234")).thenReturn("hashedCos");

        userService.register(kakaoUser);
        verify(userRepository, times(1)).save(kakaoUser);
    }

    @Test
    void 회원가입시_이메일은_공란과_잘못된형식을_거부하고_소문자로_정규화된다() {
        User emptyEmail = User.builder().username("user02").password("Pass1234!").email("   ").nickname("코코유저").build();
        when(userRepository.findByUsername("user02")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> userService.register(emptyEmail))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("이메일을 입력해주세요.");

        User badEmail = User.builder().username("user01").password("Pass1234!").email("not-an-email").build();
        when(userRepository.findByUsername("user01")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> userService.register(badEmail))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("이메일 형식에 맞지 않습니다.");

        User upperEmail = User.builder().username("user02").password("Pass1234!").email(" User02@Test.COM ").nickname("코코유저").build();
        when(userRepository.existsByNickname("코코유저")).thenReturn(false);
        when(encoder.encode("Pass1234!")).thenReturn("hashedPw");

        userService.register(upperEmail);

        assertThat(upperEmail.getEmail()).isEqualTo("user02@test.com");
        verify(userRepository, times(1)).save(upperEmail);
    }

    @Test
    void 회원가입시_이미_가입된_이메일과_60자초과_비밀번호는_거부되고_소셜회원은_대체이메일로_충돌을_회피한다() {
        User dupEmail = User.builder().username("user05").password("Pass1234!").email("dup@test.com").nickname("신규유저").build();
        when(userRepository.findByUsername("user05")).thenReturn(Optional.empty());
        when(userRepository.existsByEmailIgnoreCase("dup@test.com")).thenReturn(true);

        assertThatThrownBy(() -> userService.register(dupEmail))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("이미 가입된 이메일입니다.");

        User tooLongPw = User.builder().username("user06").password("a".repeat(61)).email("ok@test.com").build();
        when(userRepository.findByUsername("user06")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> userService.register(tooLongPw))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("비밀번호는 60자 이하로 입력해주세요.");
        verify(userRepository, never()).save(any());

        // 카카오 계정이 기존 일반 회원 이메일과 겹치면 DB UNIQUE 충돌 대신 소셜 전용 식별 이메일로 안전 저장
        User kakaoDup = User.builder()
                .username("kakao_777")
                .nickname("코코미_777")
                .password("cosSecret1234")
                .email("dup@test.com")
                .oauth("kakao")
                .build();
        when(userRepository.findByUsername("kakao_777")).thenReturn(Optional.empty());
        when(userRepository.existsByNickname("코코미_777")).thenReturn(false);
        when(encoder.encode("cosSecret1234")).thenReturn("hashedCos");

        userService.register(kakaoDup);
        assertThat(kakaoDup.getEmail()).isEqualTo("kakao_777@kakao.local");
        verify(userRepository, times(1)).save(kakaoDup);
    }

    @Test
    void 비밀번호변경시_현재비밀번호_불일치나_소셜회원은_거부되고_정상입력시_변경된다() {
        User kakaoUser = User.builder().id(2).username("kakao_111").oauth("kakao").password("cos").build();
        when(userRepository.findById(2)).thenReturn(Optional.of(kakaoUser));
        assertThatThrownBy(() -> userService.changePassword(2, "cos", "newpass123", "newpass123"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("소셜 로그인 회원은 비밀번호를 변경할 수 없습니다.");

        User general = User.builder().id(1).username("user1").password("oldHash").build();
        when(userRepository.findById(1)).thenReturn(Optional.of(general));
        when(encoder.matches("wrongPw", "oldHash")).thenReturn(false);
        assertThatThrownBy(() -> userService.changePassword(1, "wrongPw", "newpass123", "newpass123"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("현재 비밀번호가 일치하지 않습니다.");

        when(encoder.matches("oldPass12", "oldHash")).thenReturn(true);
        when(encoder.encode("newPass12")).thenReturn("newHash");
        User changed = userService.changePassword(1, "oldPass12", "newPass12", "newPass12");
        assertThat(changed.getPassword()).isEqualTo("newHash");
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

        assertThatThrownBy(() -> userService.updateProfile(req))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("이미 사용 중인 닉네임입니다.");
        assertThat(origin.getNickname()).isEqualTo("내닉네임");
    }

    @Test
    void 회원수정시_타인의_이메일과_중복되면_예외가_발생한다() {
        User origin = User.builder().id(1).username("user1").nickname("내닉").email("me@test.com").build();
        when(userRepository.findById(1)).thenReturn(Optional.of(origin));
        when(userRepository.existsByEmailIgnoreCaseAndIdNot("taken@test.com", 1)).thenReturn(true);

        assertThatThrownBy(() -> userService.updateProfile(User.builder().id(1).email("TAKEN@test.com").build()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("이미 사용 중인 이메일입니다.");
        assertThat(origin.getEmail()).isEqualTo("me@test.com");
    }

    @Test
    void 아이디_중복확인은_형식불일치나_중복이면_false_사용가능하면_true를_반환한다() {
        assertThat(userService.isUsernameAvailable("ab1")).isFalse();
        assertThat(userService.isUsernameAvailable("abcdef")).isFalse();
        verify(userRepository, never()).existsByUsername(anyString());

        when(userRepository.existsByUsername("ti0918")).thenReturn(true);
        assertThat(userService.isUsernameAvailable("ti0918")).isFalse();

        when(userRepository.existsByUsername("fresh01")).thenReturn(false);
        assertThat(userService.isUsernameAvailable(" fresh01 ")).isTrue();
    }

    @Test
    void 카카오_신규가입_기본닉네임은_실명대신_익명_코코미_형식으로_생성되며_중복시_전체ID로_회피한다() {
        when(userRepository.existsByNickname("코코미_5678")).thenReturn(false);
        assertThat(userService.generateKakaoDefaultNickname("12345678")).isEqualTo("코코미_5678");

        when(userRepository.existsByNickname("코코미_9999")).thenReturn(true);
        assertThat(userService.generateKakaoDefaultNickname("100009999")).isEqualTo("코코미_100009999");
    }

    @Test
    void 닉네임은_한글8자_영문16자_이내만_허용되고_초과시_회원가입과_회원수정에서_거부된다() {
        // 한글 8자(16단위) · 영문 16자(16단위) · 혼합(한글5+숫자6=16단위) 통과
        User korean8 = User.builder().username("user01").password("Pass1234!").email("k8@test.com").nickname("가나다라마바사아").build();
        User english16 = User.builder().username("user02").password("Pass1234!").email("e16@test.com").nickname("cocomi_dev_12345").build();
        when(userRepository.findByUsername(anyString())).thenReturn(Optional.empty());
        when(userRepository.existsByNickname(anyString())).thenReturn(false);
        when(encoder.encode("Pass1234!")).thenReturn("hashed");

        userService.register(korean8);
        userService.register(english16);
        verify(userRepository, times(2)).save(any(User.class));

        // 한글 9자(18단위) · 영문 17자(17단위) · 혼합 17단위 거부
        for (String tooLong : new String[]{"가나다라마바사아자", "cocomi_dev_123456", "코코미개발1234567"}) {
            User badJoin = User.builder().username("user03").password("Pass1234!").email("t@test.com").nickname(tooLong).build();
            assertThatThrownBy(() -> userService.register(badJoin))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessage("닉네임은 한글 8자, 영문 16자 이하로 입력해주세요.");
        }

        // 회원수정 시에도 한글 9자 / 영문 17자 거부
        User origin = User.builder().id(1).username("user01").nickname("기존닉").build();
        when(userRepository.findById(1)).thenReturn(Optional.of(origin));
        assertThatThrownBy(() -> userService.updateProfile(User.builder().id(1).nickname("가나다라마바사아자").build()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("닉네임은 한글 8자, 영문 16자 이하로 입력해주세요.");
        assertThat(origin.getNickname()).isEqualTo("기존닉");
    }

    @Test
    void 닉네임에_한글_초성이나_모음이_포함되면_회원가입과_회원수정에서_거부된다() {
        User origin = User.builder().id(1).username("user01").nickname("기존닉").build();
        when(userRepository.findByUsername(anyString())).thenReturn(Optional.empty());
        when(userRepository.findById(1)).thenReturn(Optional.of(origin));

        for (String jamoNick : new String[]{"ㅋㅋㅋ", "ㅇㅇ12", "코코미ㅎ", "안녕ㅠㅠ"}) {
            User badJoin = User.builder().username("user09").password("Pass1234!").email("j@test.com").nickname(jamoNick).build();
            assertThatThrownBy(() -> userService.register(badJoin))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessage("닉네임에는 한글 초성·모음(ㄱ~ㅎ, ㅏ~ㅣ)을 사용할 수 없습니다.");

            assertThatThrownBy(() -> userService.updateProfile(User.builder().id(1).nickname(jamoNick).build()))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessage("닉네임에는 한글 초성·모음(ㄱ~ㅎ, ㅏ~ㅣ)을 사용할 수 없습니다.");
        }
        assertThat(origin.getNickname()).isEqualTo("기존닉");
    }

    @Test
    void 닉네임_변경은_6개월_쿨다운과_일반회원_현재비밀번호_확인을_검증한다() {
        User general = User.builder()
                .id(1)
                .username("user01")
                .nickname("구닉네임")
                .password("hashedPw")
                .nicknameUpdatedAt(null)
                .build();
        when(userRepository.findById(1)).thenReturn(Optional.of(general));
        when(encoder.matches("wrongPw", "hashedPw")).thenReturn(false);

        // 현재 비밀번호 불일치 거부
        assertThatThrownBy(() -> userService.updateNickname(1, "새닉네임", "wrongPw"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("현재 비밀번호가 일치하지 않습니다.");

        // 최초 변경 성공 및 nicknameUpdatedAt 기록
        when(encoder.matches("rightPw", "hashedPw")).thenReturn(true);
        when(userRepository.existsByNicknameAndIdNot("새닉네임", 1)).thenReturn(false);
        User updated = userService.updateNickname(1, "새닉네임", "rightPw");
        assertThat(updated.getNickname()).isEqualTo("새닉네임");
        assertThat(updated.getNicknameUpdatedAt()).isNotNull();
        assertThat(updated.canChangeNicknameNow()).isFalse();

        // 6개월 이내 재변경 차단
        assertThatThrownBy(() -> userService.updateNickname(1, "또바꿀닉", "rightPw"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("닉네임은 6개월에 한 번만 변경할 수 있습니다.");

        // 6개월 경과 후에는 다시 변경 허용
        updated.changeNickname(updated.getNickname(), Timestamp.valueOf(LocalDateTime.now().minusMonths(7)));
        when(userRepository.existsByNicknameAndIdNot("칠개월후", 1)).thenReturn(false);
        User after6Months = userService.updateNickname(1, "칠개월후", "rightPw");
        assertThat(after6Months.getNickname()).isEqualTo("칠개월후");
    }

    @Test
    void 이메일_변경은_비밀번호_불일치_소셜계정_타인중복을_거부하고_정상시_변경한다() {
        User kakao = User.builder().id(2).username("kakao_1").oauth("kakao").email("k@kakao.local").build();
        when(userRepository.findById(2)).thenReturn(Optional.of(kakao));
        assertThatThrownBy(() -> userService.changeEmail(2, "any", "new@test.com"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("소셜 로그인 회원은 이메일을 변경할 수 없습니다.");

        User general = User.builder().id(1).username("user01").password("hashedPw").email("old@test.com").build();
        when(userRepository.findById(1)).thenReturn(Optional.of(general));
        when(encoder.matches("wrongPw", "hashedPw")).thenReturn(false);
        assertThatThrownBy(() -> userService.changeEmail(1, "wrongPw", "new@test.com"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("현재 비밀번호가 일치하지 않습니다.");

        when(encoder.matches("rightPw", "hashedPw")).thenReturn(true);
        when(userRepository.existsByEmailIgnoreCaseAndIdNot("dup@test.com", 1)).thenReturn(true);
        assertThatThrownBy(() -> userService.changeEmail(1, "rightPw", "dup@test.com"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("이미 사용 중인 이메일입니다.");

        when(userRepository.existsByEmailIgnoreCaseAndIdNot("fresh@test.com", 1)).thenReturn(false);
        User changed = userService.changeEmail(1, "rightPw", "FRESH@test.com");
        assertThat(changed.getEmail()).isEqualTo("fresh@test.com");
    }
}
