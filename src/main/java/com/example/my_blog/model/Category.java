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
public class Category {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private int id;

    @Column(nullable = false, length = 50, unique = true)
    private String name;

    // true면 공지사항처럼 ADMIN 권한 계정만 글쓰기·수정 가능
    @Column(nullable = false)
    private boolean adminOnly;

    @CreationTimestamp
    private Timestamp createDate;
}
