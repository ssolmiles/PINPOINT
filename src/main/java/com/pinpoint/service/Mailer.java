package com.pinpoint.service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;

/**
 * Sends account emails (password-recovery codes).
 *
 * This development mailer prints the message to the server console and appends it to data/outbox.log,
 * because the JDK has no SMTP client. For a live pilot, replace send() with an SMTP or email-API call;
 * nothing else in the code needs to change.
 */
public class Mailer {
    private final Path outbox;

    public Mailer(Path dataDir) {
        this.outbox = dataDir.resolve("outbox.log");
    }

    public void send(String to, String subject, String body) {
        String entry = "----- " + Instant.now() + "\nTo: " + to + "\nSubject: " + subject + "\n\n" + body + "\n";
        System.out.println("[mail] " + entry);
        try {
            Files.writeString(outbox, entry, StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            System.err.println("[mail] Could not write outbox: " + e.getMessage());
        }
    }
}
