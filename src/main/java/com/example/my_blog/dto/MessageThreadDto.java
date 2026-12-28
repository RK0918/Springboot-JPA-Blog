package com.example.my_blog.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MessageThreadDto {
    private int peerId;       // 탈퇴한 유저와의 대화는 0
    private String peerName;
    private String lastContent;
    private String lastDate;
    private int unreadCount;
    private int totalCount;
    private boolean withdrawn;
}
