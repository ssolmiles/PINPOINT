package com.pinpoint.service;

import com.pinpoint.db.Database;
import com.pinpoint.model.Notification;
import com.pinpoint.model.NotificationType;
import com.pinpoint.model.User;

import java.util.Comparator;
import java.util.List;

/** Inbox: reactions, comments, tags and moderation decisions, each linking to its report. */
public class NotificationService {
    private final Database db;

    public NotificationService(Database db) {
        this.db = db;
    }

    /** Adds an inbox item. Nobody is notified about their own action unless {@code includeSelf}. */
    public void notify(long recipientId, Long actorId, NotificationType type, long reportId, String message,
                       boolean includeSelf) {
        if (!includeSelf && actorId != null && actorId == recipientId) return;
        Notification n = new Notification();
        n.id = db.newNotificationId();
        n.userId = recipientId;
        n.type = type;
        n.reportId = reportId;
        n.message = message;
        n.createdAt = System.currentTimeMillis();
        db.notifications.add(n);
    }

    public List<Notification> inbox(User user) {
        return db.notifications.stream()
                .filter(n -> n.userId == user.id)
                .sorted(Comparator.comparingLong((Notification n) -> n.createdAt).reversed()
                        .thenComparing(Comparator.comparingLong((Notification n) -> n.id).reversed()))
                .limit(100)
                .toList();
    }

    public long unreadCount(User user) {
        return db.notifications.stream().filter(n -> n.userId == user.id && !n.read).count();
    }

    public void markRead(User user, long id) {
        db.notifications.stream().filter(n -> n.userId == user.id && n.id == id).forEach(n -> n.read = true);
        db.save();
    }

    public void markAllRead(User user) {
        db.notifications.stream().filter(n -> n.userId == user.id).forEach(n -> n.read = true);
        db.save();
    }
}
