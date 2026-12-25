package de.ct.manager.schedule.operations;

import java.io.IOException;
import java.util.Locale;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import de.ct.manager.schedule.util.PhotoUpload;

/** What can be uploaded as a document of the operations; always sent as a download, never shown in the page. */
public final class OperationsDocuments {

    /** Manuals may be large, like the flight manual of an aircraft. */
    public static final int MAX_BYTES = 50 * 1024 * 1024;

    static final Map<String, String> TYPES = Map.of("application/pdf", ".pdf", "image/png", ".png", "image/jpeg", ".jpg", "text/plain", ".txt",
            "application/msword", ".doc", "application/vnd.openxmlformats-officedocument.wordprocessingml.document", ".docx",
            "application/vnd.oasis.opendocument.text", ".odt");

    private OperationsDocuments() {
    }

    /** An upload as it is stored: {@code 400} for an empty file or another type, {@code 413} above 50 MB. */
    public record Upload(String fileName, String contentType, byte[] data) {

        public static Upload of(MultipartFile file) {
            if (file == null || file.isEmpty()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The file is empty");
            }
            String contentType = file.getContentType() == null ? "" : file.getContentType().toLowerCase(Locale.ROOT).split(";")[0].strip();
            if (!TYPES.containsKey(contentType)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Only PDF, Word, OpenDocument, text, PNG and JPEG files can be uploaded");
            }
            if (file.getSize() > MAX_BYTES) {
                throw new ResponseStatusException(HttpStatus.CONTENT_TOO_LARGE, "The file is larger than 50 MB");
            }
            try {
                String name = PhotoUpload.filename(file.getOriginalFilename());
                return new Upload(name == null || name.length() <= 255 ? name : name.substring(name.length() - 255), contentType, file.getBytes());
            } catch (IOException e) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The file could not be read");
            }
        }
    }

    /** A file to send. */
    public record Download(String name, String contentType, byte[] data) {
    }

    /** The name of the download: the file name, else the title with the extension of the type. */
    static String downloadName(OperationsDocument document) {
        return document.getFileName() != null ? document.getFileName() : document.getTitle() + TYPES.getOrDefault(document.getContentType(), "");
    }
}
