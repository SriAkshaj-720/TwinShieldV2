package com.twinshield.service;
import com.twinshield.dto.NotificationDTO;
import com.twinshield.entity.*;
import java.util.List;

public interface NotificationService {
    void createAndSend(User user, Transaction tx, RiskLevel riskLevel, String reasons);
    List<NotificationDTO> getByUser(Long userId);
    List<NotificationDTO> getUnreadByUser(Long userId);
    int countUnread(Long userId);
    void markAllRead(Long userId);
    void markOneRead(Long notificationId);
}
