package com.example.my_blog.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.DynamicInsert;

import java.sql.Timestamp;
import java.time.LocalDateTime;

// ORM -> java(다른언어 포함) Object -> 테이블로 매핑해주는 기술
@Data // getter/setter가 없으므로
@NoArgsConstructor // 빈 생성자
@AllArgsConstructor // 전체 생성자
@Builder // 빌더 패턴 -> 배우다 보면 알게됨
@Entity // 테이블을 만드는 어노테이션, User클래스가 MySQL에 테이블이 생성된다.
// @DynamicInsert // insert시에 null인 필드를 제외시켜준다. 다만, 이 어노테이션은 남용될 수 있기 때문에
public class User {

    // 프로젝트에서 연결된 DB(IDENTITY)의 넘버링 '전략'을 따라간다
    // mySql -> GenerationType.TABLE => 테이블에 번호를, AUTO일 경우 자동
    // 오라클 -> GenerationType.SEQUENCE
    // 여기선 MYSQL을 사용하므로 IDENTITY 에서 테이블 번호를 따라가는
    // TABLE 방식을 따르게 된다.
    @Id // Primary key
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private int id; // 시퀀스(오라틀), auto-increment(mysql)
    // 따라서 위 방식에 따라 테이블에 insert 할 때 id값은 비워놔도 자동으로 들어감

    @Column(nullable = false, length = 100, unique = true) // unique = true (중복 못들어감)
    private String username; // 로그인 식별용 아이디 (화면 공개 노출 대신 nickname 사용)

    @Column(length = 50)
    private String nickname; // 화면에 표시되는 작성자 닉네임 (일반/카카오 모두 직접 수정 가능)


    @Column(length = 100) // 123456 => 해쉬(비밀번호 암호화)
    private String password;

    @Column(nullable = false, length = 50, unique = true)
    private String email;


    // @ColumnDefault("'user'") // ' ' 주의회원가입할 때 디폴트값을 줄 수 있음 => user
    // DB는 RoleType이란게 없다.
    @Enumerated(EnumType.STRING) // Enum인데 타입은 String이다.
    private RoleType role; // String 타입말고 Enum을 쓰는게 좋다. // admin, user, manager ( 도메인(역할)을 정하여 권한 부여)

    private String oauth; // kakao, google 등으로 로그인 했을시

    // 연속 로그인 실패 횟수 (10회 도달 시 accountLocked = true로 로그인 차단)
    @Column(nullable = false)
    private int failedLoginAttempts;

    @Column(nullable = false)
    private boolean accountLocked;

    @CreationTimestamp // 시간이 자동입력
    private Timestamp createDate; // 회원 내용을 수정하는 updateDate도 필요하긴 한데 일단 이것만
    // 마찬가지로 id값과 동일하게 자동으로 입력되어 값을 비워놔도 자동으로 들어감

    // 닉네임 6개월 쿨다운 검증용 마지막 닉네임 변경 일시 (NULL이면 최초 변경 가능)
    private Timestamp nicknameUpdatedAt;

    public static final int NICKNAME_CHANGE_COOLDOWN_MONTHS = 6;

    public Timestamp getNextNicknameChangeAvailableAt() {
        if (nicknameUpdatedAt == null) {
            return null;
        }
        return Timestamp.valueOf(nicknameUpdatedAt.toLocalDateTime().plusMonths(NICKNAME_CHANGE_COOLDOWN_MONTHS));
    }

    public boolean canChangeNicknameNow() {
        Timestamp nextAvailable = getNextNicknameChangeAvailableAt();
        return nextAvailable == null || !LocalDateTime.now().isBefore(nextAvailable.toLocalDateTime());
    }

    // 기존 DB 회원(nickname == null)과 호환하면서 카카오 유저의 이메일 노출을 방지하는 표시 이름 헬퍼
    public String getDisplayName() {
        if (nickname != null && !nickname.isBlank()) {
            return nickname;
        }
        if ("kakao".equals(oauth)) {
            int idx = (username != null) ? username.lastIndexOf("_") : -1;
            String suffix = (idx != -1 && idx + 1 < username.length())
                    ? username.substring(idx + 1)
                    : String.valueOf(id);
            String shortId = suffix.length() > 4 ? suffix.substring(suffix.length() - 4) : suffix;
            return "카카오유저_" + shortId;
        }
        return username;
    }

}
