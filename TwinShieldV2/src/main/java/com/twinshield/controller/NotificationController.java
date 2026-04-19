package com.twinshield.controller;
import com.twinshield.dto.NotificationDTO;
import com.twinshield.service.NotificationService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/notifications")
@CrossOrigin(origins = "*")
public class NotificationController {

    @Autowired private NotificationService notificationService;

    /** Get all notifications for a user */
    @GetMapping("/{userId}")
    public ResponseEntity<List<NotificationDTO>> getAll(@PathVariable Long userId) {
        return ResponseEntity.ok(notificationService.getByUser(userId));
    }

    /** Get unread count */
    @GetMapping("/{userId}/unread-count")
    public ResponseEntity<Map<String, Integer>> unreadCount(@PathVariable Long userId) {
        return ResponseEntity.ok(Map.of("count", notificationService.countUnread(userId)));
    }

    /** Mark all notifications as read */
    @PutMapping("/{userId}/mark-all-read")
    public ResponseEntity<Map<String, String>> markAllRead(@PathVariable Long userId) {
        notificationService.markAllRead(userId);
        return ResponseEntity.ok(Map.of("status", "All notifications marked as read"));
    }

    /** Mark single notification as read */
    @PutMapping("/read/{notificationId}")
    public ResponseEntity<Map<String, String>> markOneRead(@PathVariable Long notificationId) {
        notificationService.markOneRead(notificationId);
        return ResponseEntity.ok(Map.of("status", "Notification marked as read"));
    }
}
