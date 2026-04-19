package com.twinshield.repository;
import com.twinshield.entity.Notification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.List;

@Repository
public interface NotificationRepository extends JpaRepository<Notification, Long> {

    /** All notifications for a user, newest first */
    List<Notification> findByUserIdOrderByCreatedAtDesc(Long userId);

    /** Only unread notifications for a user */
    List<Notification> findByUserIdAndIsReadFalseOrderByCreatedAtDesc(Long userId);

    /** Count unread notifications for a user */
    int countByUserIdAndIsReadFalse(Long userId);
}
