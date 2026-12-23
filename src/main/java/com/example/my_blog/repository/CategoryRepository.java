package com.example.my_blog.repository;

import com.example.my_blog.model.Category;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CategoryRepository extends JpaRepository<Category, Integer> {
    boolean existsByName(String name);

    Optional<Category> findByName(String name);

    // 공지사항(adminOnly=true)이 항상 맨 앞에 오고, 나머지 게시판은 생성 순으로 정렬
    List<Category> findAllByOrderByAdminOnlyDescIdAsc();
}
