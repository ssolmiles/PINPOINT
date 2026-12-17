package com.pinpoint.service;

import com.pinpoint.db.Database;
import com.pinpoint.http.ApiException;
import com.pinpoint.model.Comment;
import com.pinpoint.model.NewsLink;
import com.pinpoint.model.NotificationType;
import com.pinpoint.model.Reaction;
import com.pinpoint.model.ReactionType;
import com.pinpoint.model.Report;
import com.pinpoint.model.ReportUpdate;
import com.pinpoint.model.User;

import java.util.Comparator;
import java.util.List;

/** Module D community tools (reactions, comments) and the News Link Integration feature. */
public class InteractionService {
    public static final int COMMENT_MAX = 300;
    public static final int NEWS_TITLE_MAX = 120;

    private final Database db;
    private final ProfanityFilter profanity;
    private final NotificationService notifications;

    public InteractionService(Database db, ProfanityFilter profanity, NotificationService notifications) {
        this.db = db;
        this.profanity = profanity;
        this.notifications = notifications;
    }

    private Report publicReport(long id) {
        return db.reportById(id).filter(Report::isPublic)
                .orElseThrow(() -> ApiException.notFound("Only verified reports can be reacted to or discussed."));
    }

    /** Toggles a reaction on or off. Returns true when the reaction is now on. */
    public boolean toggleReaction(User user, long reportId, String typeRaw) {
        ReactionType type = ReactionType.parse(typeRaw);
        if (type == null) throw ApiException.badRequest("INVALID_REACTION", "Unknown reaction.", "type");
        Report r = publicReport(reportId);
        boolean removed = db.reactions.removeIf(x -> x.reportId == r.id && x.userId == user.id && x.type == type);
        if (!removed) {
            Reaction x = new Reaction();
            x.reportId = r.id;
            x.userId = user.id;
            x.type = type;
            x.createdAt = System.currentTimeMillis();
            db.reactions.add(x);
            notifications.notify(r.ownerId, user.id, NotificationType.REACTION, r.id, false,
                    "reaction", "user", user.publicName(), "code", r.code);
        }
        db.save();
        return !removed;
    }

    public Comment addComment(User user, long reportId, String text) {
        Report r = publicReport(reportId);
        String clean = Validator.cleanText(text);
        Validator.meaningful(Validator.required(clean, "text"), "text");
        Validator.maxLength(clean, COMMENT_MAX, "text", "Comments");
        profanity.check(clean, "text", "comment");
        Comment c = new Comment();
        c.id = db.newCommentId();
        c.reportId = r.id;
        c.userId = user.id;
        c.text = clean;
        c.createdAt = System.currentTimeMillis();
        db.comments.add(c);
        notifications.notify(r.ownerId, user.id, NotificationType.COMMENT, r.id, false,
                "comment", "user", user.publicName(), "code", r.code, "text", preview(clean));
        // Officials tagged to the report see residents' comments in their inbox too.
        for (User o : db.accountsOf(r.taggedOfficialIds)) {
            if (o.id == r.ownerId) continue;
            notifications.notify(o.id, user.id, NotificationType.COMMENT, r.id, false,
                    "commentTagged", "user", user.publicName(), "code", r.code, "text", preview(clean));
        }
        db.log(user, "COMMENTED", r.id, null, preview(clean));
        db.save();
        return c;
    }

    public void deleteComment(User user, long commentId) {
        Comment c = db.commentById(commentId).filter(x -> !x.deleted)
                .orElseThrow(() -> ApiException.notFound("That comment could not be found."));
        if (!user.isAdmin() && c.userId != user.id) throw ApiException.forbidden("You can only delete your own comments.");
        c.deleted = true;
        db.log(user, c.userId == user.id ? "COMMENT_DELETED" : "COMMENT_REMOVED", c.reportId, c.userId == user.id ? null : c.userId, preview(c.text));
        db.save();
    }

    public List<Comment> comments(long reportId) {
        return db.comments.stream().filter(c -> c.reportId == reportId && !c.deleted)
                .sorted(Comparator.comparingLong(c -> c.createdAt)).toList();
    }

    public NewsLink addNews(User user, long reportId, String url, String title) {
        Report r = publicReport(reportId);
        String cleanUrl = Validator.url(url);
        String cleanTitle = Validator.cleanText(title);
        Validator.required(cleanTitle, "title");
        Validator.maxLength(cleanTitle, NEWS_TITLE_MAX, "title", "Headline");
        profanity.check(cleanTitle, "title", "headline");
        boolean duplicate = r.newsLinks.stream().anyMatch(n -> n.url.equalsIgnoreCase(cleanUrl));
        if (duplicate) throw ApiException.badRequest("DUPLICATE_LINK", "That link is already shared on this report.", "url");
        if (r.newsLinks.size() >= 20) throw ApiException.badRequest("TOO_MANY_LINKS", "This report already has 20 links.", "url");

        long now = System.currentTimeMillis();
        NewsLink n = new NewsLink();
        n.id = db.newNewsId();
        n.url = cleanUrl;
        n.title = cleanTitle;
        n.addedBy = user.id;
        n.addedAt = now;
        r.newsLinks.add(n);
        r.updates.add(new ReportUpdate(now, "NEWS", "News link shared: " + cleanTitle));
        notifications.notify(r.ownerId, user.id, NotificationType.NEWS, r.id, false,
                "news", "user", user.publicName(), "code", r.code);
        db.save();
        return n;
    }

    public void removeNews(User user, long reportId, long newsId) {
        Report r = db.reportById(reportId).orElseThrow(() -> ApiException.notFound("That report could not be found."));
        NewsLink n = r.newsLinks.stream().filter(x -> x.id == newsId).findFirst()
                .orElseThrow(() -> ApiException.notFound("That link could not be found."));
        if (!user.isAdmin() && n.addedBy != user.id) throw ApiException.forbidden("You can only remove links you shared.");
        r.newsLinks.remove(n);
        db.save();
    }

    private static String preview(String s) {
        return s.length() <= 60 ? s : s.substring(0, 57) + "...";
    }
}
