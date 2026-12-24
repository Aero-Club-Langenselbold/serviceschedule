package de.ct.manager.schedule.maintenance;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import de.ct.manager.schedule.user.UserDetailsImpl;
import de.ct.manager.schedule.util.PhotoUpload;
import lombok.extern.slf4j.Slf4j;

/**
 * The photo of an inventory item, with a small version for the selection lists (made by the browser, sent along with the
 * photo; without one the photo itself is shown there). Every member sees them, maintenance administrators change them
 * (enforced by {@link MaintenanceInventoryController}).
 */
@Service
@Slf4j
public class InventoryPhotoService {

    private final MaintenanceInventoryItemRepository itemRepository;
    private final MaintenanceInventoryPhotoRepository photos;
    private final MaintenanceInventoryPhotoContentRepository contents;

    public InventoryPhotoService(MaintenanceInventoryItemRepository itemRepository, MaintenanceInventoryPhotoRepository photos,
            MaintenanceInventoryPhotoContentRepository contents) {
        this.itemRepository = itemRepository;
        this.photos = photos;
        this.contents = contents;
    }

    /** A picture to send. */
    public record Download(String id, String name, String contentType, byte[] data) {
    }

    /** Photo id per item id; items without photo are missing. */
    @Transactional(readOnly = true)
    public Map<String, String> photoIds() {
        return photos.findAllPhotoIds().stream()
                .collect(Collectors.toMap(MaintenanceInventoryPhotoRepository.PhotoOfItem::getItemId, MaintenanceInventoryPhotoRepository.PhotoOfItem::getPhotoId));
    }

    /**
     * Replaces the photo: JPEG, PNG, WebP or GIF up to 10 MB ({@link PhotoUpload}), the small version the same (optional).
     */
    @Transactional
    public void upload(String itemId, MultipartFile file, MultipartFile thumbnailFile, UserDetailsImpl currentUser) {
        MaintenanceInventoryItem item = find(itemId);
        PhotoUpload photo = PhotoUpload.of(file);
        PhotoUpload thumbnail = thumbnailFile == null || thumbnailFile.isEmpty() ? null : PhotoUpload.of(thumbnailFile);
        store(item, photo.filename(), photo.contentType(), photo.data(), thumbnail == null ? null : thumbnail.contentType(),
                thumbnail == null ? null : thumbnail.data());
        log.info("User {} uploaded a photo of inventory item {}", currentUser.getUsername(), item.getName());
    }

    @Transactional
    public void delete(String itemId, UserDetailsImpl currentUser) {
        MaintenanceInventoryItem item = find(itemId);
        remove(item);
        log.info("User {} deleted the photo of inventory item {}", currentUser.getUsername(), item.getName());
    }

    /** The photo of the original for its copy (a variant of the same thing looks the same until somebody replaces it). */
    @Transactional
    public void copy(MaintenanceInventoryItem original, MaintenanceInventoryItem copy) {
        photos.findByItemId(original.getId()).ifPresent(photo -> {
            byte[] data = first(contents.findData(photo.getId()));
            if (data != null) {
                store(copy, photo.getFilename(), photo.getContentType(), data, photo.getThumbnailContentType(),
                        photo.getThumbnailContentType() == null ? null : first(contents.findThumbnail(photo.getId())));
            }
        });
    }

    /** Removes the photo of an item, if it has one (before the item is deleted). */
    @Transactional
    public void remove(MaintenanceInventoryItem item) {
        photos.findByItemId(item.getId()).ifPresent(photo -> {
            contents.deleteByPhoto(photo);
            photos.delete(photo);
            // the unique item id needs the old row gone before a new one is inserted
            photos.flush();
        });
    }

    @Transactional(readOnly = true)
    public Download photo(String itemId) {
        MaintenanceInventoryPhoto photo = photoOf(itemId);
        byte[] data = first(contents.findData(photo.getId()));
        if (data == null) {
            throw MaintenanceAccess.notFound("Photo");
        }
        return new Download(photo.getId(), photo.getFilename(), photo.getContentType(), data);
    }

    /** The small version for the selection lists; the photo itself when there is none. */
    @Transactional(readOnly = true)
    public Download thumbnail(String itemId) {
        MaintenanceInventoryPhoto photo = photoOf(itemId);
        byte[] thumbnail = photo.getThumbnailContentType() == null ? null : first(contents.findThumbnail(photo.getId()));
        return thumbnail == null ? photo(itemId) : new Download(photo.getId(), null, photo.getThumbnailContentType(), thumbnail);
    }

    // ---

    private MaintenanceInventoryItem find(String id) {
        return itemRepository.findById(id).orElseThrow(() -> MaintenanceAccess.notFound("Inventory item"));
    }

    private MaintenanceInventoryPhoto photoOf(String itemId) {
        return photos.findByItemId(find(itemId).getId()).orElseThrow(() -> MaintenanceAccess.notFound("Photo"));
    }

    private void store(MaintenanceInventoryItem item, String filename, String contentType, byte[] data, String thumbnailContentType, byte[] thumbnail) {
        remove(item);
        MaintenanceInventoryPhoto photo = new MaintenanceInventoryPhoto();
        photo.setItem(item);
        photo.setFilename(filename);
        photo.setContentType(contentType);
        photo.setThumbnailContentType(thumbnail == null ? null : thumbnailContentType);
        photo.setSize(data.length);
        photo.setUploadedAt(Instant.now());
        photos.saveAndFlush(photo);
        MaintenanceInventoryPhotoContent content = new MaintenanceInventoryPhotoContent();
        content.setPhoto(photo);
        content.setData(data);
        content.setThumbnail(thumbnail);
        contents.save(content);
    }

    private static byte[] first(List<byte[]> values) {
        return values.isEmpty() ? null : values.getFirst();
    }
}
