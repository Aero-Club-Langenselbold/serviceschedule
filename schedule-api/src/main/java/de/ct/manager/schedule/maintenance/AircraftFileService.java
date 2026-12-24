package de.ct.manager.schedule.maintenance;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import de.ct.manager.schedule.maintenance.MaintenanceDtos.AircraftManual;
import de.ct.manager.schedule.user.UserDetailsImpl;
import de.ct.manager.schedule.util.PhotoUpload;
import de.ct.manager.schedule.util.WebAddress;
import lombok.extern.slf4j.Slf4j;

/**
 * The photo and the manual of an aircraft or other equipment. Every member sees them, aircraft administrators (maintenance or
 * operations) change them. The manual is either an uploaded PDF or a link: setting one removes the other.
 */
@Service
@Slf4j
public class AircraftFileService {

    /** Largest manual accepted (50 MB); spring.servlet.multipart.max-file-size has to allow it. */
    public static final int MAX_MANUAL_BYTES = 50 * 1024 * 1024;

    private static final byte[] PDF_MAGIC = "%PDF-".getBytes(StandardCharsets.US_ASCII);

    private final MaintenanceAircraftRepository aircraftRepository;
    private final MaintenanceAircraftFileRepository files;
    private final MaintenanceAircraftFileContentRepository contents;

    public AircraftFileService(MaintenanceAircraftRepository aircraftRepository, MaintenanceAircraftFileRepository files,
            MaintenanceAircraftFileContentRepository contents) {
        this.aircraftRepository = aircraftRepository;
        this.files = files;
        this.contents = contents;
    }

    /** What the lists of aircraft carry: the id of the photo (changes with every upload) and the manual. */
    public record Media(String photoId, AircraftManual manual) {

        public static final Media NONE = new Media(null, null);
    }

    /** A file to send. */
    public record Download(String name, String contentType, byte[] data) {
    }

    /** Per aircraft id; aircraft without photo or manual are missing. */
    @Transactional(readOnly = true)
    public Map<String, Media> media() {
        Map<String, String> photos = new HashMap<>();
        Map<String, MaintenanceAircraftFile> manuals = new HashMap<>();
        for (MaintenanceAircraftFile file : files.findAllBy()) {
            String aircraftId = file.getAircraft().getId();
            if (file.getKind() == AircraftFileKind.PHOTO) {
                photos.put(aircraftId, file.getId());
            } else {
                manuals.put(aircraftId, file);
            }
        }
        Map<String, Media> media = new HashMap<>();
        for (MaintenanceAircraft aircraft : aircraftRepository.findAll()) {
            MaintenanceAircraftFile manualFile = manuals.get(aircraft.getId());
            AircraftManual manual = manualFile != null ? new AircraftManual(manualFile.getFileName(), manualFile.getSizeBytes(), null)
                    : aircraft.getManualUrl() != null ? new AircraftManual(null, null, aircraft.getManualUrl()) : null;
            if (manual != null || photos.containsKey(aircraft.getId())) {
                media.put(aircraft.getId(), new Media(photos.get(aircraft.getId()), manual));
            }
        }
        return media;
    }

    public static Media of(Map<String, Media> media, String aircraftId) {
        return media.getOrDefault(aircraftId, Media.NONE);
    }

    // --- photo

    /** Replaces the photo: JPEG, PNG, WebP or GIF up to 10 MB ({@link PhotoUpload}). */
    @Transactional
    public void uploadPhoto(String aircraftId, MultipartFile upload, UserDetailsImpl currentUser) {
        MaintenanceAircraft aircraft = find(aircraftId);
        PhotoUpload photo = PhotoUpload.of(upload);
        store(aircraft, AircraftFileKind.PHOTO, photo.filename(), photo.contentType(), photo.data());
        log.info("User {} uploaded a photo of {}", currentUser.getUsername(), aircraft.getRegistration());
    }

    @Transactional
    public void deletePhoto(String aircraftId, UserDetailsImpl currentUser) {
        MaintenanceAircraft aircraft = find(aircraftId);
        remove(aircraft, AircraftFileKind.PHOTO);
        log.info("User {} deleted the photo of {}", currentUser.getUsername(), aircraft.getRegistration());
    }

    @Transactional(readOnly = true)
    public Download photo(String aircraftId) {
        return download(find(aircraftId), AircraftFileKind.PHOTO, "photo");
    }

    // --- manual

    /** Replaces the manual by a PDF up to 50 MB ({@code 400} for anything else, {@code 413} above); a link goes. */
    @Transactional
    public void uploadManual(String aircraftId, MultipartFile upload, UserDetailsImpl currentUser) {
        MaintenanceAircraft aircraft = find(aircraftId);
        if (upload == null || upload.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The file is empty");
        }
        if (upload.getSize() > MAX_MANUAL_BYTES) {
            throw new ResponseStatusException(HttpStatus.CONTENT_TOO_LARGE, "The manual is larger than 50 MB");
        }
        byte[] data;
        try {
            data = upload.getBytes();
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The file could not be read");
        }
        if (!"application/pdf".equalsIgnoreCase(upload.getContentType()) || data.length < PDF_MAGIC.length
                || !Arrays.equals(data, 0, PDF_MAGIC.length, PDF_MAGIC, 0, PDF_MAGIC.length)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Only PDF files can be uploaded");
        }
        store(aircraft, AircraftFileKind.MANUAL, PhotoUpload.filename(upload.getOriginalFilename()), "application/pdf", data);
        aircraft.setManualUrl(null);
        log.info("User {} uploaded the manual of {}", currentUser.getUsername(), aircraft.getRegistration());
    }

    /** Links the manual (http(s), {@code 400} otherwise or blank); an uploaded one goes. */
    @Transactional
    public void linkManual(String aircraftId, String url, UserDetailsImpl currentUser) {
        MaintenanceAircraft aircraft = find(aircraftId);
        String checked = WebAddress.check(url);
        if (checked == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The link is missing");
        }
        if (checked.length() > 2000) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The link is too long");
        }
        remove(aircraft, AircraftFileKind.MANUAL);
        aircraft.setManualUrl(checked);
        log.info("User {} linked the manual of {}", currentUser.getUsername(), aircraft.getRegistration());
    }

    /** Removes the uploaded manual or the link. */
    @Transactional
    public void deleteManual(String aircraftId, UserDetailsImpl currentUser) {
        MaintenanceAircraft aircraft = find(aircraftId);
        remove(aircraft, AircraftFileKind.MANUAL);
        aircraft.setManualUrl(null);
        log.info("User {} removed the manual of {}", currentUser.getUsername(), aircraft.getRegistration());
    }

    @Transactional(readOnly = true)
    public Download manual(String aircraftId) {
        MaintenanceAircraft aircraft = find(aircraftId);
        return download(aircraft, AircraftFileKind.MANUAL, aircraft.getRegistration() + ".pdf");
    }

    // ---

    private MaintenanceAircraft find(String id) {
        return aircraftRepository.findById(id).orElseThrow(() -> MaintenanceAccess.notFound("Aircraft"));
    }

    private void store(MaintenanceAircraft aircraft, AircraftFileKind kind, String fileName, String contentType, byte[] data) {
        remove(aircraft, kind);
        MaintenanceAircraftFile file = new MaintenanceAircraftFile();
        file.setAircraft(aircraft);
        file.setKind(kind);
        file.setFileName(fileName);
        file.setContentType(contentType);
        file.setSizeBytes(data.length);
        file.setUploadedAt(Instant.now());
        files.saveAndFlush(file);
        MaintenanceAircraftFileContent content = new MaintenanceAircraftFileContent();
        content.setFile(file);
        content.setData(data);
        contents.save(content);
    }

    private void remove(MaintenanceAircraft aircraft, AircraftFileKind kind) {
        files.findByAircraftIdAndKind(aircraft.getId(), kind).ifPresent(file -> {
            contents.deleteByFile(file);
            files.delete(file);
            // the unique constraint (aircraft, kind) needs the old row gone before the new one is inserted
            files.flush();
        });
    }

    private Download download(MaintenanceAircraft aircraft, AircraftFileKind kind, String fallbackName) {
        MaintenanceAircraftFile file = files.findByAircraftIdAndKind(aircraft.getId(), kind).orElseThrow(() -> MaintenanceAccess.notFound("File"));
        byte[] data = contents.findByFileId(file.getId()).map(MaintenanceAircraftFileContent::getData).orElseThrow(() -> MaintenanceAccess.notFound("File"));
        return new Download(file.getFileName() != null ? file.getFileName() : fallbackName, file.getContentType(), data);
    }
}
