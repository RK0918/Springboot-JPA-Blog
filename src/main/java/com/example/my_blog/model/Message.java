package com.example.my_blog.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;

import java.sql.Timestamp;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Entity
@Table(name = "Message")
public class Message {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private int id;

    // 회원 탈퇴 시 FK를 NULL로 분리(익명화)해 상대방 쪽지함에 '탈퇴한 유저'로 보존
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "senderId")
    private User sender;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "receiverId")
    private User receiver;

    @Column(nullable = false, length = 1000)
    private String content;

    // 수신자 읽음 여부 (Lombok/Hibernate 충돌 방지를 위해 checked 사용, MySQL BIT(1))
    @Column(nullable = false)
    private boolean checked;

    // 양측 독립 삭제(Soft Delete): 한쪽이 지워도 상대방 쪽지함에는 유지
    @Column(nullable = false)
    private boolean deletedBySender;

    @Column(nullable = false)
    private boolean deletedByReceiver;

    @CreationTimestamp
    private Timestamp createDate;
}
