package com.pinpoint.service;

import com.pinpoint.http.ApiException;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.UUID;

/**
 * Stores photo evidence in data/uploads.
 *
 * Only real JPG and PNG files up to 10 MB are accepted (checked by file signature, not by name).
 * JPEG metadata segments (EXIF, which can hold the phone's GPS position and owner details) are removed
 * before saving, in line with the proposal's data-privacy requirement.
 */
public class ImageStore {
    public static final int MAX_BYTES = 10 * 1024 * 1024;
    private final Path dir;

    public ImageStore(Path dataDir) throws IOException {
        this.dir = dataDir.resolve("uploads");
        Files.createDirectories(dir);
    }

    /** Accepts a browser data URL ("data:image/png;base64,....") and returns the stored file name. */
    public String saveDataUrl(String dataUrl) {
        if (dataUrl == null || dataUrl.isBlank()) {
            throw Validator.empty("photo");
        }
        int comma = dataUrl.indexOf(',');
        if (!dataUrl.startsWith("data:") || comma < 0 || !dataUrl.substring(0, comma).contains(";base64")) {
            throw badPhoto();
        }
        byte[] bytes;
        try {
            bytes = Base64.getDecoder().decode(dataUrl.substring(comma + 1).trim());
        } catch (IllegalArgumentException e) {
            throw badPhoto();
        }
        if (bytes.length > MAX_BYTES) {
            throw ApiException.badRequest("TOO_LARGE", "Photos can be up to 10 MB.", "photo");
        }
        String ext;
        if (isPng(bytes)) {
            ext = "png";
        } else if (isJpeg(bytes)) {
            ext = "jpg";
            bytes = stripJpegMetadata(bytes);
        } else {
            throw badPhoto();
        }
        String name = UUID.randomUUID() + "." + ext;
        try {
            Files.write(dir.resolve(name), bytes);
        } catch (IOException e) {
            throw new IllegalStateException("Could not store photo", e);
        }
        return name;
    }

    /** Stores a PNG generated on the server (sample-data illustrations) and returns its file name. */
    public String savePng(byte[] png) {
        if (!isPng(png)) throw new IllegalArgumentException("Not a PNG");
        String name = UUID.randomUUID() + ".png";
        try {
            Files.write(dir.resolve(name), png);
        } catch (IOException e) {
            throw new IllegalStateException("Could not store photo", e);
        }
        return name;
    }

    public byte[] read(String name) throws IOException {
        if (name == null || !name.matches("[0-9a-f-]{36}\\.(png|jpg)")) return null;
        Path p = dir.resolve(name);
        return Files.exists(p) ? Files.readAllBytes(p) : null;
    }

    public void delete(String name) {
        if (name == null || !name.matches("[0-9a-f-]{36}\\.(png|jpg)")) return;
        try {
            Files.deleteIfExists(dir.resolve(name));
        } catch (IOException ignored) {
            // A leftover file is harmless; it is no longer referenced or served.
        }
    }

    public static String contentType(String name) {
        return name.endsWith(".png") ? "image/png" : "image/jpeg";
    }

    private static ApiException badPhoto() {
        return ApiException.badRequest("BAD_PHOTO", "Upload a JPG or PNG photo.", "photo");
    }

    private static boolean isPng(byte[] b) {
        return b.length > 8 && (b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G';
    }

    private static boolean isJpeg(byte[] b) {
        return b.length > 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF;
    }

    /** Copies a JPEG while skipping APP1..APP15 (EXIF/XMP/etc.) and COM segments. */
    static byte[] stripJpegMetadata(byte[] in) {
        ByteArrayOutputStream out = new ByteArrayOutputStream(in.length);
        out.write(0xFF);
        out.write(0xD8);
        int i = 2;
        while (i + 4 <= in.length) {
            if ((in[i] & 0xFF) != 0xFF) return in;                 // unexpected layout: keep original
            int marker = in[i + 1] & 0xFF;
            if (marker == 0xDA) {                                    // start of scan: copy the rest as-is
                out.write(in, i, in.length - i);
                return out.toByteArray();
            }
            int len = ((in[i + 2] & 0xFF) << 8) | (in[i + 3] & 0xFF);
            if (len < 2 || i + 2 + len > in.length) return in;
            boolean metadata = (marker >= 0xE1 && marker <= 0xEF) || marker == 0xFE;
            if (!metadata) out.write(in, i, 2 + len);
            i += 2 + len;
        }
        return in;
    }
}
