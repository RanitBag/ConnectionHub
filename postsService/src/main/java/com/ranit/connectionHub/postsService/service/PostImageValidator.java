package com.ranit.connectionHub.postsService.service;

import com.ranit.connectionHub.postsService.exception.BadRequestException;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.Locale;
import java.util.Set;

/**
 * Accepts only real JPEG, PNG, GIF or WebP images up to 5 MB.
 * <p>
 * The declared Content-Type is chosen by the client, so it is not trusted on its own: the file's first bytes
 * ("magic numbers") must match an allowed image format too. Uploaded files land in a public S3 bucket, so this
 * stops it from hosting HTML, scripts or executables disguised as images.
 */
@Component
public class PostImageValidator {

    static final long MAX_SIZE_BYTES = 5L * 1024 * 1024;
    private static final Set<String> ALLOWED_TYPES = Set.of("image/jpeg", "image/png", "image/gif", "image/webp");

    public void validate(MultipartFile file) {
        if (file.getSize() > MAX_SIZE_BYTES) {
            throw new BadRequestException("Image must be at most 5 MB");
        }
        String declared = file.getContentType() == null ? "" : file.getContentType().toLowerCase(Locale.ROOT);
        if (!ALLOWED_TYPES.contains(declared)) {
            throw new BadRequestException("Only JPEG, PNG, GIF or WebP images are allowed");
        }
        String detected = detectImageType(file);
        if (!declared.equals(detected)) {
            throw new BadRequestException("The file content is not a valid " + declared.substring("image/".length()).toUpperCase(Locale.ROOT) + " image");
        }
    }

    private static String detectImageType(MultipartFile file) {
        byte[] head;
        try (InputStream in = file.getInputStream()) {
            head = in.readNBytes(12);
        } catch (IOException e) {
            throw new BadRequestException("Could not read the uploaded file");
        }
        if (startsWith(head, 0xFF, 0xD8, 0xFF)) return "image/jpeg";
        if (startsWith(head, 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A)) return "image/png";
        if (startsWith(head, 'G', 'I', 'F', '8')) return "image/gif";
        if (startsWith(head, 'R', 'I', 'F', 'F') && head.length >= 12
                && Arrays.equals(Arrays.copyOfRange(head, 8, 12), new byte[]{'W', 'E', 'B', 'P'})) return "image/webp";
        return "unknown";
    }

    private static boolean startsWith(byte[] data, int... prefix) {
        if (data.length < prefix.length) return false;
        for (int i = 0; i < prefix.length; i++) {
            if ((data[i] & 0xFF) != prefix[i]) return false;
        }
        return true;
    }
}
