package com.example.my_blog.repository;

import com.example.my_blog.model.Notification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface NotificationRepository extends JpaRepository<Notification, Integer> {

    List<Notification> findTop20ByReceiverIdAndCheckedFalseOrderByIdDesc(int receiverId);

    boolean existsByBoardIdAndType(int boardId, String type);

    Optional<Notification> findByIdAndReceiverId(int id, int receiverId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE Notification n SET n.checked = true WHERE n.receiver.id = :receiverId AND n.checked = false")
    void markAllCheckedByReceiverId(@Param("receiverId") int receiverId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE Notification n SET n.checked = true WHERE n.receiver.id = :receiverId AND n.board.id = :boardId AND n.checked = false")
    void markCheckedByReceiverIdAndBoardId(@Param("receiverId") int receiverId, @Param("boardId") int boardId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("DELETE FROM Notification n WHERE n.board.id = :boardId")
    void deleteByBoardId(@Param("boardId") int boardId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("DELETE FROM Notification n WHERE n.receiver.id = :receiverId")
    void deleteByReceiverId(@Param("receiverId") int receiverId);
}
