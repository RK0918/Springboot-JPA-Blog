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
@Table(name = "Notification")
public class Notification {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private int id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "receiverId", nullable = false)
    private User receiver;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "boardId", nullable = false)
    private Board board;

    @Column(nullable = false, length = 20)
    private String type; // REPLY, POPULAR_10

    @Column(nullable = false, length = 200)
    private String message;

    // boolean isRead 대신 checked 사용 (Lombok/Hibernate 프로퍼티명 충돌 방지, MySQL BIT(1))
    @Column(nullable = false)
    private boolean checked;

    @CreationTimestamp
    private Timestamp createDate;
}
