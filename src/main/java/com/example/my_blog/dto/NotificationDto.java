package com.example.my_blog.dto;

import com.example.my_blog.model.Notification;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.text.SimpleDateFormat;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class NotificationDto {
    private int id;
    private int boardId;
    private String type;
    private String message;
    private String createDate;

    public static NotificationDto from(Notification notification) {
        String formatted = "";
        if (notification.getCreateDate() != null) {
            formatted = new SimpleDateFormat("MM.dd HH:mm").format(notification.getCreateDate());
        }
        return new NotificationDto(
                notification.getId(),
                notification.getBoard().getId(),
                notification.getType(),
                notification.getMessage(),
                formatted
        );
    }
}
