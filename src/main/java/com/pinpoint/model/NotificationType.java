package com.pinpoint.model;

/** Kinds of Inbox notifications. TASK and PROOF go to officials and admins. */
public enum NotificationType {
    REACTION, COMMENT, TAG, NEWS, VERIFIED, REJECTED, EDITED, DELETED, PROGRESS, TASK, PROOF
}
