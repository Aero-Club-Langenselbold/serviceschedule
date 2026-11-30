package de.ct.manager.schedule.logbook;

import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import de.ct.manager.schedule.util.AbstractPersistentEntity;
import de.ct.manager.schedule.util.PhotoUpload;
import jakarta.persistence.Basic;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

/** The image of a {@link LogbookPhoto}. */
@Entity
@Table(name = "maintenance_logbook_photo_content")
@Data
@EqualsAndHashCode(callSuper = true)
public class LogbookPhotoContent extends AbstractPersistentEntity {

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "photo_id", nullable = false, unique = true)
    @OnDelete(action = OnDeleteAction.CASCADE)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private LogbookPhoto photo;

    /** bytea in PostgreSQL; the length only matters for the schema Hibernate creates in the tests (H2). */
    @Basic(fetch = FetchType.LAZY)
    @Column(nullable = false, length = PhotoUpload.MAX_BYTES)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private byte[] data;
}
