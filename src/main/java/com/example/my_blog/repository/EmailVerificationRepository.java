package com.example.my_blog.repository;

import com.example.my_blog.model.EmailVerification;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface EmailVerificationRepository extends JpaRepository<EmailVerification, Integer> {

    Optional<EmailVerification> findTop1ByEmailAndPurposeOrderByIdDesc(String email, String purpose);
}
