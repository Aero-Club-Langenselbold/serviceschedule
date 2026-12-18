package de.ct.manager.schedule.event;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import de.ct.manager.schedule.tenant.AbstractTenantEntity;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

/**
 * A motion (Antrag) of an event: a title, optionally a text, a link and an uploaded file ({@link ClubEventMotionFile}), and who
 * brought it in. Polls may refer to it; once one of them was opened the motion stays as it was voted on.
 */
@Entity
@Table(name = "club_event_motion")
@Data
@EqualsAndHashCode(callSuper = true)
public class ClubEventMotion extends AbstractTenantEntity {

    public static final int TITLE_LENGTH = 300;
    public static final int DESCRIPTION_LENGTH = 5000;
    public static final int URL_LENGTH = 2000;
    public static final int FILE_NAME_LENGTH = 255;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "event_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private ClubEvent event;

    @Column(nullable = false)
    private int position;

    @Column(length = TITLE_LENGTH, nullable = false)
    private String title;

    @Column(length = DESCRIPTION_LENGTH)
    private String description;

    @Column(length = URL_LENGTH)
    private String url;

    /** {@code null} without file or if the browser sent no name. */
    @Column(name = "file_name", length = FILE_NAME_LENGTH)
    private String fileName;

    /** {@code null}: no file uploaded. */
    @Column(name = "content_type", length = 100)
    private String contentType;

    @Column(name = "size_bytes")
    private Long sizeBytes;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    @ElementCollection
    @CollectionTable(name = "club_event_motion_mover", joinColumns = @JoinColumn(name = "motion_id"))
    @OrderColumn(name = "position")
    @OnDelete(action = OnDeleteAction.CASCADE)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private List<MotionMover> movers = new ArrayList<>();

    public boolean hasFile() {
        return contentType != null;
    }
}
