package com.pinpoint.service;

import com.pinpoint.util.Tls;

import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.util.Base64;
import java.util.Properties;

/**
 * Sends account emails (password-recovery codes).
 *
 * When mail.smtp.host is set in config/pinpoint.properties, messages go out through that SMTP server
 * (for example Gmail with an app password: smtp.gmail.com, port 587 with STARTTLS or 465 with SSL).
 * Without it, or if sending fails, the message is printed in the server window and saved to
 * data/outbox.log, so codes can still be read during development.
 */
public class Mailer {
    private static final int TIMEOUT_MS = 15_000;

    private final Path outbox;
    private final String host;
    private final int port;
    private final boolean ssl;
    private final String username;
    private final String password;
    private final String from;

    public Mailer(Path dataDir, Properties p) {
        this.outbox = dataDir.resolve("outbox.log");
        this.host = p.getProperty("mail.smtp.host", "").trim();
        this.port = Integer.parseInt(p.getProperty("mail.smtp.port", "587").trim());
        this.ssl = Boolean.parseBoolean(p.getProperty("mail.smtp.ssl", String.valueOf(port == 465)).trim());
        this.username = p.getProperty("mail.smtp.username", "").trim();
        this.password = p.getProperty("mail.smtp.password", "").trim();
        String fromSetting = p.getProperty("mail.from", "").trim();
        this.from = fromSetting.isEmpty() ? username : fromSetting;
    }

    /** True when real email delivery is set up. */
    public boolean configured() {
        return !host.isEmpty() && !from.isEmpty();
    }

    /** Sends the message. Returns false (after saving it to the outbox) when it could not be delivered. */
    public boolean send(String to, String subject, String body) {
        if (configured()) {
            try {
                smtp(to, subject, body);
                System.out.println("[mail] Sent \"" + subject + "\" to " + to);
                return true;
            } catch (IOException e) {
                System.err.println("[mail] SMTP delivery failed: " + e.getMessage());
                writeOutbox(to, subject, body);
                return false;
            }
        }
        writeOutbox(to, subject, body);
        return true;
    }

    private void writeOutbox(String to, String subject, String body) {
        String entry = "----- " + Instant.now() + "\nTo: " + to + "\nSubject: " + subject + "\n\n" + body + "\n";
        System.out.println("[mail] " + entry);
        try {
            Files.writeString(outbox, entry, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            System.err.println("[mail] Could not write outbox: " + e.getMessage());
        }
    }

    // ------------------------------------------------------------------ minimal SMTP client (RFC 5321)

    /** TLS over a connected socket, checking that the certificate belongs to the SMTP host. */
    private SSLSocket secure(Socket plain) throws IOException {
        SSLSocketFactory factory = Tls.context().getSocketFactory();
        SSLSocket tls = (SSLSocket) factory.createSocket(plain, host, port, true);
        SSLParameters params = tls.getSSLParameters();
        params.setEndpointIdentificationAlgorithm("HTTPS");   // hostname check (RFC 6125 rules, as for HTTPS)
        tls.setSSLParameters(params);
        tls.startHandshake();
        return tls;
    }

    private void smtp(String to, String subject, String body) throws IOException {
        Socket socket = new Socket();
        socket.connect(new InetSocketAddress(host, port), TIMEOUT_MS);
        socket.setSoTimeout(TIMEOUT_MS);
        if (ssl) socket = secure(socket);
        try {
            Conversation c = new Conversation(socket);
            c.expect(220);
            c.command("EHLO pinpoint", 250);
            if (!ssl) {
                c.command("STARTTLS", 220);
                SSLSocket tls = secure(socket);
                socket = tls;
                c = new Conversation(tls);
                c.command("EHLO pinpoint", 250);
            }
            if (!username.isEmpty()) {
                c.command("AUTH LOGIN", 334);
                c.command(b64(username), 334);
                c.command(b64(password), 235);
            }
            c.command("MAIL FROM:<" + from + ">", 250);
            c.command("RCPT TO:<" + to + ">", 250);
            c.command("DATA", 354);
            String message = "From: PINPOINT <" + from + ">\r\n"
                    + "To: <" + to + ">\r\n"
                    + "Subject: " + subject + "\r\n"
                    + "MIME-Version: 1.0\r\n"
                    + "Content-Type: text/plain; charset=UTF-8\r\n"
                    + "Content-Transfer-Encoding: base64\r\n\r\n"
                    + Base64.getMimeEncoder().encodeToString(body.getBytes(StandardCharsets.UTF_8)) + "\r\n.";
            c.command(message, 250);
            c.command("QUIT", 221);
        } finally {
            socket.close();
        }
    }

    private static String b64(String s) {
        return Base64.getEncoder().encodeToString(s.getBytes(StandardCharsets.UTF_8));
    }

    /** One SMTP exchange: send a line, read the (possibly multi-line) reply, check its code. */
    private static final class Conversation {
        private final BufferedReader in;
        private final OutputStream out;

        Conversation(Socket socket) throws IOException {
            this.in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
            this.out = socket.getOutputStream();
        }

        void command(String line, int expected) throws IOException {
            out.write((line + "\r\n").getBytes(StandardCharsets.UTF_8));
            out.flush();
            expect(expected);
        }

        void expect(int expected) throws IOException {
            String line;
            do {
                line = in.readLine();
                if (line == null) throw new IOException("The mail server closed the connection.");
            } while (line.length() > 3 && line.charAt(3) == '-');
            if (!line.startsWith(String.valueOf(expected))) {
                throw new IOException("The mail server answered: " + line);
            }
        }
    }
}
