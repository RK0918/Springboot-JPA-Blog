package com.example.my_blog.service;

import com.example.my_blog.dto.MessageDto;
import com.example.my_blog.model.Message;
import com.example.my_blog.model.User;
import com.example.my_blog.repository.MessageRepository;
import com.example.my_blog.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.text.SimpleDateFormat;

@Service
@RequiredArgsConstructor
public class MessageService {

    public static final int MAX_CONTENT_LENGTH = 1000;
    private static final String WITHDRAWN_USER_NAME = "탈퇴한 유저";

    private final MessageRepository messageRepository;
    private final UserRepository userRepository;

    @Transactional
    public MessageDto send(int senderId, String rawReceiverNickname, String rawContent) {
        String receiverNickname = (rawReceiverNickname == null) ? "" : rawReceiverNickname.trim();
        String content = (rawContent == null) ? "" : rawContent.trim();

        if (receiverNickname.isEmpty()) {
            throw new IllegalArgumentException("받는 사람의 닉네임을 입력해주세요.");
        }
        if (content.isEmpty()) {
            throw new IllegalArgumentException("쪽지 내용을 입력해주세요.");
        }
        if (content.length() > MAX_CONTENT_LENGTH) {
            throw new IllegalArgumentException("쪽지는 최대 " + MAX_CONTENT_LENGTH + "자까지 입력할 수 있습니다.");
        }

        User sender = userRepository.findById(senderId)
                .orElseThrow(() -> new IllegalArgumentException("발신 회원 정보를 찾을 수 없습니다."));
        User receiver = userRepository.findByNickname(receiverNickname)
                .orElseThrow(() -> new IllegalArgumentException("해당 닉네임의 회원을 찾을 수 없습니다."));

        if (receiver.getId() == senderId) {
            throw new IllegalArgumentException("자기 자신에게는 쪽지를 보낼 수 없습니다.");
        }

        Message saved = messageRepository.save(Message.builder()
                .sender(sender)
                .receiver(receiver)
                .content(content)
                .checked(false)
                .deletedBySender(false)
                .deletedByReceiver(false)
                .build());

        return toDto(saved, senderId);
    }

    @Transactional(readOnly = true)
    public Page<MessageDto> getReceived(int userId, Pageable pageable) {
        return messageRepository.findReceived(userId, pageable)
                .map(msg -> toDto(msg, userId));
    }

    @Transactional(readOnly = true)
    public Page<MessageDto> getSent(int userId, Pageable pageable) {
        return messageRepository.findSent(userId, pageable)
                .map(msg -> toDto(msg, userId));
    }

    @Transactional(readOnly = true)
    public long getUnreadCount(int userId) {
        return messageRepository.countByReceiverIdAndDeletedByReceiverFalseAndCheckedFalse(userId);
    }

    @Transactional
    public MessageDto readMessage(int messageId, int loginUserId) {
        Message msg = messageRepository.findDetailById(messageId)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않거나 삭제된 쪽지입니다."));

        boolean isReceiver = msg.getReceiver() != null
                && msg.getReceiver().getId() == loginUserId
                && !msg.isDeletedByReceiver();
        boolean isSender = msg.getSender() != null
                && msg.getSender().getId() == loginUserId
                && !msg.isDeletedBySender();

        if (!isReceiver && !isSender) {
            throw new AccessDeniedException("쪽지를 열람할 권한이 없습니다.");
        }

        if (isReceiver && !msg.isChecked()) {
            msg.setChecked(true);
        }
        return toDto(msg, loginUserId);
    }

    @Transactional
    public void deleteMessage(int messageId, int loginUserId) {
        Message msg = messageRepository.findDetailById(messageId)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않거나 삭제된 쪽지입니다."));

        boolean isReceiver = msg.getReceiver() != null
                && msg.getReceiver().getId() == loginUserId
                && !msg.isDeletedByReceiver();
        boolean isSender = msg.getSender() != null
                && msg.getSender().getId() == loginUserId
                && !msg.isDeletedBySender();

        if (!isReceiver && !isSender) {
            throw new AccessDeniedException("쪽지를 삭제할 권한이 없습니다.");
        }

        if (isReceiver) {
            msg.setDeletedByReceiver(true);
        }
        if (isSender) {
            msg.setDeletedBySender(true);
        }

        // 발신자·수신자 모두 삭제한 쪽지는 DB에서 물리 정리
        if (msg.isDeletedBySender() && msg.isDeletedByReceiver()) {
            messageRepository.delete(msg);
        }
    }

    private MessageDto toDto(Message msg, int viewerUserId) {
        User sender = msg.getSender();
        User receiver = msg.getReceiver();
        boolean isReceiver = receiver != null && receiver.getId() == viewerUserId;

        return MessageDto.builder()
                .id(msg.getId())
                .senderId(sender != null ? sender.getId() : null)
                .senderName(sender != null ? sender.getDisplayName() : WITHDRAWN_USER_NAME)
                .receiverId(receiver != null ? receiver.getId() : null)
                .receiverName(receiver != null ? receiver.getDisplayName() : WITHDRAWN_USER_NAME)
                .content(msg.getContent())
                .checked(msg.isChecked())
                .canReply(isReceiver && sender != null)
                .createDate(msg.getCreateDate() != null
                        ? new SimpleDateFormat("yyyy.MM.dd HH:mm").format(msg.getCreateDate())
                        : "")
                .build();
    }
}
