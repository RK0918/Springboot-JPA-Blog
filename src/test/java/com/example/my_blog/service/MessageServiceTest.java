package com.example.my_blog.service;

import com.example.my_blog.dto.MessageDto;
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
}
