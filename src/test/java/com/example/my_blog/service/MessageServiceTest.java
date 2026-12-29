package com.example.my_blog.service;

import com.example.my_blog.dto.MessageDto;
import com.example.my_blog.dto.MessageThreadDto;
import com.example.my_blog.model.Message;
import com.example.my_blog.model.User;
import com.example.my_blog.repository.MessageRepository;
import com.example.my_blog.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MessageServiceTest {

    @Mock
    private MessageRepository messageRepository;

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private MessageService messageService;

    @Test
    void 쪽지_발송은_공란_1000자초과_없는닉네임_자기수신을_차단하고_정상시_저장한다() {
        assertThatThrownBy(() -> messageService.send(1, "상대", "   "))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("쪽지 내용을 입력해주세요.");

        assertThatThrownBy(() -> messageService.send(1, "상대", "a".repeat(1001)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("최대 1000자");

        User sender = User.builder().id(1).username("user1").nickname("보내는이").build();
        when(userRepository.findById(1)).thenReturn(Optional.of(sender));
        when(userRepository.findByNickname("없는사람")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> messageService.send(1, "없는사람", "안녕"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("해당 닉네임의 회원을 찾을 수 없습니다.");

        when(userRepository.findByNickname("보내는이")).thenReturn(Optional.of(sender));
        assertThatThrownBy(() -> messageService.send(1, "보내는이", "나에게"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("자기 자신에게는 쪽지를 보낼 수 없습니다.");

        User receiver = User.builder().id(2).username("user2").nickname("받는이").build();
        when(userRepository.findByNickname("받는이")).thenReturn(Optional.of(receiver));
        when(messageRepository.save(any(Message.class))).thenAnswer(inv -> {
            Message m = inv.getArgument(0);
            m.setId(10);
            m.setCreateDate(Timestamp.from(Instant.now()));
            return m;
        });

        MessageDto dto = messageService.send(1, "받는이", "안녕하세요!");
        assertThat(dto.getId()).isEqualTo(10);
        assertThat(dto.getSenderName()).isEqualTo("보내는이");
        assertThat(dto.getReceiverName()).isEqualTo("받는이");
        assertThat(dto.isChecked()).isFalse();
    }

    @Test
    void 쪽지_열람은_수신자일때만_읽음처리하고_제3자_접근은_403_차단하며_탈퇴발신자는_답장불가다() {
        User sender = User.builder().id(1).nickname("발신자").build();
        User receiver = User.builder().id(2).nickname("수신자").build();
        Message msg = Message.builder()
                .id(5)
                .sender(sender)
                .receiver(receiver)
                .content("비밀 쪽지")
                .checked(false)
                .deletedBySender(false)
                .deletedByReceiver(false)
                .build();
        when(messageRepository.findDetailById(5)).thenReturn(Optional.of(msg));

        // 제3자(ID 99) 열람 시 AccessDeniedException (IDOR 방어)
        assertThatThrownBy(() -> messageService.readMessage(5, 99))
                .isInstanceOf(AccessDeniedException.class);
        assertThat(msg.isChecked()).isFalse();

        // 발신자 열람 시에는 읽음 처리되지 않음
        MessageDto bySender = messageService.readMessage(5, 1);
        assertThat(msg.isChecked()).isFalse();
        assertThat(bySender.isCanReply()).isFalse();

        // 수신자 열람 시 읽음 처리 + 답장 가능
        MessageDto byReceiver = messageService.readMessage(5, 2);
        assertThat(msg.isChecked()).isTrue();
        assertThat(byReceiver.isCanReply()).isTrue();

        // 발신자 탈퇴(sender == null) 시 '탈퇴한 유저' 표시 및 답장 불가
        msg.setSender(null);
        MessageDto withdrawnSender = messageService.readMessage(5, 2);
        assertThat(withdrawnSender.getSenderName()).isEqualTo("탈퇴한 유저");
        assertThat(withdrawnSender.isCanReply()).isFalse();
    }

    @Test
    void 쪽지_삭제는_한쪽만_삭제시_상대방에게_유지되고_양측모두_삭제시_DB에서_물리삭제된다() {
        User sender = User.builder().id(1).nickname("발신자").build();
        User receiver = User.builder().id(2).nickname("수신자").build();
        Message msg = Message.builder()
                .id(7)
                .sender(sender)
                .receiver(receiver)
                .content("삭제 테스트")
                .deletedBySender(false)
                .deletedByReceiver(false)
                .build();
        when(messageRepository.findDetailById(7)).thenReturn(Optional.of(msg));

        // 제3자 삭제 시도 차단
        assertThatThrownBy(() -> messageService.deleteMessage(7, 99))
                .isInstanceOf(AccessDeniedException.class);

        // 발신자만 삭제 -> Soft Delete만 적용, 수신자는 계속 열람 가능
        messageService.deleteMessage(7, 1);
        assertThat(msg.isDeletedBySender()).isTrue();
        assertThat(msg.isDeletedByReceiver()).isFalse();
        verify(messageRepository, never()).delete(any());

        // 이미 삭제한 발신자가 다시 열람하려 하면 차단
        assertThatThrownBy(() -> messageService.readMessage(7, 1))
                .isInstanceOf(AccessDeniedException.class);

        // 수신자까지 삭제 -> 양측 모두 삭제되어 물리 삭제 수행
        messageService.deleteMessage(7, 2);
        assertThat(msg.isDeletedByReceiver()).isTrue();
        verify(messageRepository, times(1)).delete(msg);
    }

    @Test
    void 유저별_쪽지_스레드_묶기와_대화방_증분조회_및_읽음처리가_정상_동작한다() {
        User me = User.builder().id(1).nickname("나").build();
        User peer = User.builder().id(2).nickname("미츠하").build();
        Timestamp now = Timestamp.from(Instant.now());

        // 최신순으로 3건: 미츠하 2건(안읽음 1 + 내가 보낸 1) + 탈퇴한 유저 1건
        Message m3 = Message.builder().id(30).sender(peer).receiver(me).content("즐추").checked(false).createDate(now).build();
        Message m2 = Message.builder().id(20).sender(me).receiver(peer).content("새복많").checked(true).createDate(now).build();
        Message m1 = Message.builder().id(10).sender(null).receiver(me).content("예전 쪽지").checked(true).createDate(now).build();
        when(messageRepository.findAllVisibleForUser(1)).thenReturn(List.of(m3, m2, m1));

        List<MessageThreadDto> threads = messageService.getThreads(1);
        assertThat(threads).hasSize(2);
        assertThat(threads.get(0).getPeerId()).isEqualTo(2);
        assertThat(threads.get(0).getPeerName()).isEqualTo("미츠하");
        assertThat(threads.get(0).getLastContent()).isEqualTo("즐추");
        assertThat(threads.get(0).getTotalCount()).isEqualTo(2);
        assertThat(threads.get(0).getUnreadCount()).isEqualTo(1);
        assertThat(threads.get(1).getPeerId()).isEqualTo(0);
        assertThat(threads.get(1).isWithdrawn()).isTrue();

        // 대화방 조회 시 실제로 반환된 수신 메시지 상한(id=30)까지만 읽음 처리 + afterId 이후 증분 조회 + 마지막 읽힌 내 메시지 ID 반환
        when(userRepository.findById(2)).thenReturn(Optional.of(peer));
        when(messageRepository.findThreadMessages(1, 2, 10)).thenReturn(List.of(m2, m3));
        when(messageRepository.findMaxReadSentId(1, 2)).thenReturn(20);
        when(messageRepository.countByReceiverIdAndDeletedByReceiverFalseAndCheckedFalse(1)).thenReturn(0L);

        Map<String, Object> detail = messageService.getThreadDetail(1, 2, 10);
        verify(messageRepository, times(1)).markThreadAsReadUpTo(1, 2, 30);
        assertThat(m3.isChecked()).isTrue();
        assertThat(detail.get("peerName")).isEqualTo("미츠하");
        assertThat(detail.get("canSend")).isEqualTo(true);
        assertThat(detail.get("lastReadSentId")).isEqualTo(20);

        // 새 미읽음 수신 메시지가 없는 폴링에서는 불필요한 읽음 UPDATE를 실행하지 않음
        when(messageRepository.findThreadMessages(1, 2, 30)).thenReturn(List.of());
        messageService.getThreadDetail(1, 2, 30);
        verify(messageRepository, times(1)).markThreadAsReadUpTo(anyInt(), anyInt(), anyInt());

        // 탈퇴한 유저(peerId=0)에게는 발송 차단
        assertThatThrownBy(() -> messageService.sendToPeer(1, 0, "안녕"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("탈퇴한 유저에게는 쪽지를 보낼 수 없습니다.");
    }
}
