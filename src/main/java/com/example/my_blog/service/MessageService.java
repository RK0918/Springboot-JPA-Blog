package com.example.my_blog.service;

import com.example.my_blog.dto.MessageDto;
import com.example.my_blog.dto.MessageThreadDto;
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
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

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
        if (receiverNickname.isEmpty()) {
            throw new IllegalArgumentException("받는 사람의 닉네임을 입력해주세요.");
        }
        String content = validateContent(rawContent);
        User receiver = userRepository.findByNickname(receiverNickname)
                .orElseThrow(() -> new IllegalArgumentException("해당 닉네임의 회원을 찾을 수 없습니다."));
        return sendInternal(senderId, receiver, content);
    }

    @Transactional
    public MessageDto sendToPeer(int senderId, int peerId, String rawContent) {
        if (peerId <= 0) {
            throw new IllegalArgumentException("탈퇴한 유저에게는 쪽지를 보낼 수 없습니다.");
        }
        String content = validateContent(rawContent);
        User receiver = userRepository.findById(peerId)
                .orElseThrow(() -> new IllegalArgumentException("받는 회원을 찾을 수 없습니다."));
        return sendInternal(senderId, receiver, content);
    }

    private String validateContent(String rawContent) {
        String content = (rawContent == null) ? "" : rawContent.trim();
        if (content.isEmpty()) {
            throw new IllegalArgumentException("쪽지 내용을 입력해주세요.");
        }
        if (content.length() > MAX_CONTENT_LENGTH) {
            throw new IllegalArgumentException("쪽지는 최대 " + MAX_CONTENT_LENGTH + "자까지 입력할 수 있습니다.");
        }
        return content;
    }

    private MessageDto sendInternal(int senderId, User receiver, String content) {
        if (receiver.getId() == senderId) {
            throw new IllegalArgumentException("자기 자신에게는 쪽지를 보낼 수 없습니다.");
        }
        User sender = userRepository.findById(senderId)
                .orElseThrow(() -> new IllegalArgumentException("발신 회원 정보를 찾을 수 없습니다."));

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

    /**
     * 같은 상대방과 주고받은 쪽지를 1개의 대화방으로 묶어 최신 메시지 순으로 반환한다.
     */
    @Transactional(readOnly = true)
    public List<MessageThreadDto> getThreads(int userId) {
        List<Message> allMessages = messageRepository.findAllVisibleForUser(userId);
        Map<Integer, MessageThreadDto> grouped = new LinkedHashMap<>();
        SimpleDateFormat threadDateFmt = new SimpleDateFormat("MM-dd HH:mm", Locale.KOREA);

        for (Message msg : allMessages) {
            boolean sentByMe = msg.getSender() != null && msg.getSender().getId() == userId;
            User peer = sentByMe ? msg.getReceiver() : msg.getSender();
            int peerKey = (peer != null) ? peer.getId() : 0;
            String peerName = (peer != null) ? peer.getDisplayName() : WITHDRAWN_USER_NAME;

            MessageThreadDto thread = grouped.get(peerKey);
            if (thread == null) {
                thread = MessageThreadDto.builder()
                        .peerId(peerKey)
                        .peerName(peerName)
                        .lastContent(msg.getContent())
                        .lastDate(msg.getCreateDate() != null ? threadDateFmt.format(msg.getCreateDate()) : "")
                        .unreadCount(0)
                        .totalCount(0)
                        .withdrawn(peer == null)
                        .build();
                grouped.put(peerKey, thread);
            }

            thread.setTotalCount(thread.getTotalCount() + 1);
            if (!sentByMe && !msg.isChecked()) {
                thread.setUnreadCount(thread.getUnreadCount() + 1);
            }
        }
        return new ArrayList<>(grouped.values());
    }

    @Transactional(readOnly = true)
    public String resolvePeerName(int peerId) {
        if (peerId <= 0) {
            return WITHDRAWN_USER_NAME;
        }
        return userRepository.findById(peerId)
                .map(User::getDisplayName)
                .orElseThrow(() -> new IllegalArgumentException("대화 상대를 찾을 수 없습니다."));
    }

    /**
     * 특정 상대방과의 대화방 메시지(afterId 이후 증분)를 조회하고,
     * 상대방에게서 받은 미읽음 쪽지를 자동으로 읽음 처리한다.
     */
    @Transactional
    public Map<String, Object> getThreadDetail(int userId, int peerId, int afterId) {
        if (peerId == userId) {
            throw new IllegalArgumentException("자기 자신과의 대화방은 열 수 없습니다.");
        }

        String peerName;
        boolean canSend;
        List<Message> messages;
        int lastReadSentId = 0;

        if (peerId <= 0) {
            peerName = WITHDRAWN_USER_NAME;
            canSend = false;
            messages = messageRepository.findWithdrawnThreadMessages(userId, Math.max(0, afterId));
            // 실제로 클라이언트에 전달되는 수신 메시지만 읽음 처리 (미표시 메시지 선읽음 방지 + 변경 없을 때 UPDATE 생략)
            int maxUnreadId = findMaxUnreadReceivedId(messages, userId);
            if (maxUnreadId > 0) {
                messageRepository.markWithdrawnThreadAsReadUpTo(userId, maxUnreadId);
                markInMemoryRead(messages, userId, maxUnreadId);
            }
        } else {
            User peer = userRepository.findById(peerId)
                    .orElseThrow(() -> new IllegalArgumentException("대화 상대를 찾을 수 없습니다."));
            peerName = peer.getDisplayName();
            canSend = true;
            messages = messageRepository.findThreadMessages(userId, peerId, Math.max(0, afterId));
            int maxUnreadId = findMaxUnreadReceivedId(messages, userId);
            if (maxUnreadId > 0) {
                messageRepository.markThreadAsReadUpTo(userId, peerId, maxUnreadId);
                markInMemoryRead(messages, userId, maxUnreadId);
            }
            lastReadSentId = messageRepository.findMaxReadSentId(userId, peerId);
        }

        List<MessageDto> dtoList = messages.stream()
                .map(msg -> toDto(msg, userId))
                .toList();

        return Map.of(
                "peerId", Math.max(0, peerId),
                "peerName", peerName,
                "canSend", canSend,
                "messages", dtoList,
                "lastReadSentId", lastReadSentId,
                "unreadCount", getUnreadCount(userId)
        );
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

    private int findMaxUnreadReceivedId(List<Message> messages, int receiverId) {
        int maxId = 0;
        for (Message msg : messages) {
            if (msg.getReceiver() != null
                    && msg.getReceiver().getId() == receiverId
                    && !msg.isChecked()
                    && msg.getId() > maxId) {
                maxId = msg.getId();
            }
        }
        return maxId;
    }

    private void markInMemoryRead(List<Message> messages, int receiverId, int maxId) {
        for (Message msg : messages) {
            if (msg.getReceiver() != null
                    && msg.getReceiver().getId() == receiverId
                    && msg.getId() <= maxId) {
                msg.setChecked(true);
            }
        }
    }

    private MessageDto toDto(Message msg, int viewerUserId) {
        User sender = msg.getSender();
        User receiver = msg.getReceiver();
        boolean isMine = sender != null && sender.getId() == viewerUserId;
        boolean isReceiver = receiver != null && receiver.getId() == viewerUserId;

        String fullDate = "";
        String dateKey = "";
        String timeLabel = "";
        if (msg.getCreateDate() != null) {
            fullDate = new SimpleDateFormat("yyyy.MM.dd HH:mm", Locale.KOREA).format(msg.getCreateDate());
            dateKey = new SimpleDateFormat("yyyy년 M월 d일 (EEEE)", Locale.KOREA).format(msg.getCreateDate());
            timeLabel = new SimpleDateFormat("(E) a h시 mm분", Locale.KOREA).format(msg.getCreateDate());
        }

        return MessageDto.builder()
                .id(msg.getId())
                .senderId(sender != null ? sender.getId() : null)
                .senderName(sender != null ? sender.getDisplayName() : WITHDRAWN_USER_NAME)
                .receiverId(receiver != null ? receiver.getId() : null)
                .receiverName(receiver != null ? receiver.getDisplayName() : WITHDRAWN_USER_NAME)
                .content(msg.getContent())
                .checked(msg.isChecked())
                .mine(isMine)
                .canReply(isReceiver && sender != null)
                .createDate(fullDate)
                .dateKey(dateKey)
                .timeLabel(timeLabel)
                .build();
    }
}
