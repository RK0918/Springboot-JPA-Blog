package com.example.my_blog.repository;

import com.example.my_blog.model.Message;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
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

    // 유저별 대화 스레드 묶기용: 본인이 볼 수 있는 송수신 전체 쪽지 1회 조회 (LEFT JOIN FETCH로 N+1 방지)
    @Query("SELECT m FROM Message m LEFT JOIN FETCH m.sender LEFT JOIN FETCH m.receiver " +
            "WHERE (m.receiver.id = :userId AND m.deletedByReceiver = false) " +
            "   OR (m.sender.id = :userId AND m.deletedBySender = false) " +
            "ORDER BY m.id DESC")
    List<Message> findAllVisibleForUser(@Param("userId") int userId);

    // 특정 상대방과의 대화 내역 조회 (afterId 이후 증분 조회로 근실시간 동기화 지원)
    @Query("SELECT m FROM Message m LEFT JOIN FETCH m.sender LEFT JOIN FETCH m.receiver " +
            "WHERE m.id > :afterId AND (" +
            "   (m.sender.id = :userId AND m.receiver.id = :peerId AND m.deletedBySender = false) " +
            "   OR (m.sender.id = :peerId AND m.receiver.id = :userId AND m.deletedByReceiver = false)" +
            ") ORDER BY m.id ASC")
    List<Message> findThreadMessages(
            @Param("userId") int userId,
            @Param("peerId") int peerId,
            @Param("afterId") int afterId);

    // 탈퇴한 유저(sender 또는 receiver가 NULL)와의 대화 내역 조회
    @Query("SELECT m FROM Message m LEFT JOIN FETCH m.sender LEFT JOIN FETCH m.receiver " +
            "WHERE m.id > :afterId AND (" +
            "   (m.sender.id = :userId AND m.receiver IS NULL AND m.deletedBySender = false) " +
            "   OR (m.sender IS NULL AND m.receiver.id = :userId AND m.deletedByReceiver = false)" +
            ") ORDER BY m.id ASC")
    List<Message> findWithdrawnThreadMessages(
            @Param("userId") int userId,
            @Param("afterId") int afterId);

    @Modifying
    @Query("UPDATE Message m SET m.checked = true " +
            "WHERE m.receiver.id = :receiverId AND m.sender.id = :senderId " +
            "AND m.deletedByReceiver = false AND m.checked = false AND m.id <= :maxId")
    int markThreadAsReadUpTo(
            @Param("receiverId") int receiverId,
            @Param("senderId") int senderId,
            @Param("maxId") int maxId);

    @Modifying
    @Query("UPDATE Message m SET m.checked = true " +
            "WHERE m.receiver.id = :receiverId AND m.sender IS NULL " +
            "AND m.deletedByReceiver = false AND m.checked = false AND m.id <= :maxId")
    int markWithdrawnThreadAsReadUpTo(
            @Param("receiverId") int receiverId,
            @Param("maxId") int maxId);

    @Query("SELECT COALESCE(MAX(m.id), 0) FROM Message m " +
            "WHERE m.sender.id = :senderId AND m.receiver.id = :receiverId " +
            "AND m.deletedBySender = false AND m.checked = true")
    int findMaxReadSentId(@Param("senderId") int senderId, @Param("receiverId") int receiverId);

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
