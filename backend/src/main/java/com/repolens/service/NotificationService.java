package com.repolens.service;

import com.repolens.dto.NotificationDto;
import com.repolens.dto.PagedResponse;
import com.repolens.entity.Notification;
import com.repolens.entity.RepositoryEntity;
import com.repolens.entity.User;
import com.repolens.exception.ResourceNotFoundException;
import com.repolens.repository.NotificationRepository;
import java.util.Map;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class NotificationService {

    private final NotificationRepository notificationRepository;

    public NotificationService(NotificationRepository notificationRepository) {
        this.notificationRepository = notificationRepository;
    }

    @Transactional
    public void createNotification(
            User user,
            RepositoryEntity repository,
            String type,
            String severity,
            String title,
            String message,
            String linkUrl) {
        if (!isEnabledForUser(user, type)) {
            return;
        }
        Notification notification = new Notification();
        notification.setUser(user);
        notification.setRepository(repository);
        notification.setType(type);
        notification.setSeverity(severity);
        notification.setTitle(title);
        notification.setMessage(message);
        notification.setLinkUrl(linkUrl);
        notification.setRead(false);
        notificationRepository.save(notification);
    }

    @Transactional(readOnly = true)
    public PagedResponse<NotificationDto> listNotifications(Long userId, int page, int size) {
        Page<Notification> result = notificationRepository.findByUserIdOrderByCreatedAtDesc(
                userId, PageRequest.of(Math.max(0, page), Math.min(100, Math.max(1, size))));
        return PagedResponse.from(result.map(this::toDto));
    }

    @Transactional(readOnly = true)
    public Map<String, Long> getUnreadCount(Long userId) {
        return Map.of("unreadCount", notificationRepository.countByUserIdAndReadFalse(userId));
    }

    @Transactional
    public NotificationDto markAsRead(Long userId, Long notificationId) {
        Notification notification = notificationRepository.findByIdAndUserId(notificationId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Notification not found."));
        notification.setRead(true);
        return toDto(notificationRepository.save(notification));
    }

    @Transactional
    public Map<String, Integer> markAllAsRead(Long userId) {
        int updated = notificationRepository.markAllReadByUserId(userId);
        return Map.of("updated", updated);
    }

    private boolean isEnabledForUser(User user, String type) {
        return switch (type) {
            case "SYNC_COMPLETED" -> user.isNotifySyncComplete();
            case "SYNC_FAILED" -> user.isNotifySyncFailed();
            case "NEW_ACTIVITY" -> user.isNotifyNewActivity();
            case "NEW_RELEASE" -> user.isNotifyNewReleases();
            case "ISSUE_PR_ACTIVITY" -> user.isNotifyIssuesPrs();
            default -> true;
        };
    }

    public NotificationDto toDto(Notification n) {
        return new NotificationDto(
                n.getId(),
                n.getRepository() != null ? n.getRepository().getId() : null,
                n.getRepository() != null ? n.getRepository().getFullName() : null,
                n.getType(),
                n.getSeverity(),
                n.getTitle(),
                n.getMessage(),
                n.getLinkUrl(),
                n.isRead(),
                n.getCreatedAt()
        );
    }
}
