package de.ct.manager.schedule.util;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Set;

import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

/**
 * An uploaded photo (winch book, logbook) after checking it: JPEG, PNG, WebP or GIF up to {@link #MAX_BYTES}; the UI
 * scales photos down before uploading them.
 */
public record PhotoUpload(String contentType, String filename, byte[] data) {

    /** Largest photo accepted (10 MB). */
    public static final int MAX_BYTES = 10 * 1024 * 1024;

    public static final Set<String> TYPES = Set.of("image/jpeg", "image/png", "image/webp", "image/gif");

    /** Checks the upload: {@code 400} for an empty file or another type, {@code 413} above 10 MB. */
    public static PhotoUpload of(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The photo is empty");
        }
        String contentType = file.getContentType() == null ? "" : file.getContentType().toLowerCase();
        if (!TYPES.contains(contentType)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Only JPEG, PNG, WebP and GIF images can be uploaded");
        }
        if (file.getSize() > MAX_BYTES) {
            throw new ResponseStatusException(HttpStatus.CONTENT_TOO_LARGE, "The photo is larger than 10 MB");
        }
        try {
            return new PhotoUpload(contentType, filename(file.getOriginalFilename()), file.getBytes());
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The photo could not be read");
        }
    }

    /** The image as response; photos never change (they are only deleted), so the browser may cache them. */
    public static ResponseEntity<byte[]> response(String id, String contentType, String filename, byte[] data) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.parseMediaType(contentType));
        headers.setContentDisposition(ContentDisposition.inline().filename(filename == null ? id : filename, StandardCharsets.UTF_8).build());
        headers.setCacheControl(CacheControl.maxAge(Duration.ofDays(1)).cachePrivate());
        return new ResponseEntity<>(data, headers, HttpStatus.OK);
    }

    /** The file name without any path the browser may send, at most 255 characters; null if there is none. */
    public static String filename(String original) {
        if (original == null || original.isBlank()) {
            return null;
        }
        String name = original.replace('\\', '/');
        name = name.substring(name.lastIndexOf('/') + 1).strip();
        return name.isEmpty() ? null : name.length() > 255 ? name.substring(name.length() - 255) : name;
    }
}
