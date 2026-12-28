package com.example.my_blog.repository;

import com.example.my_blog.model.Message;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface MessageRepository extends JpaRepository<Message, Integer> {

    @Query(value = "SELECT m FROM Message m LEFT JOIN FETCH m.sender " +
            "WHERE m.receiver.id = :userId AND m.deletedByReceiver = false ORDER BY m.id DESC",
            countQuery = "SELECT COUNT(m) FROM Message m WHERE m.receiver.id = :userId AND m.deletedByReceiver = false")
    Page<Message> findReceived(@Param("userId") int userId, Pageable pageable);

    @Query(value = "SELECT m FROM Message m LEFT JOIN FETCH m.receiver " +
            "WHERE m.sender.id = :userId AND m.deletedBySender = false ORDER BY m.id DESC",
            countQuery = "SELECT COUNT(m) FROM Message m WHERE m.sender.id = :userId AND m.deletedBySender = false")
    Page<Message> findSent(@Param("userId") int userId, Pageable pageable);

    @Query("SELECT m FROM Message m LEFT JOIN FETCH m.sender LEFT JOIN FETCH m.receiver WHERE m.id = :id")
    Optional<Message> findDetailById(@Param("id") int id);

    long countByReceiverIdAndDeletedByReceiverFalseAndCheckedFalse(int receiverId);

    @Modifying
    @Query("UPDATE Message m SET m.sender = NULL, m.deletedBySender = true WHERE m.sender.id = :userId")
    void detachSender(@Param("userId") int userId);

    @Modifying
    @Query("UPDATE Message m SET m.receiver = NULL, m.deletedByReceiver = true WHERE m.receiver.id = :userId")
    void detachReceiver(@Param("userId") int userId);
}
