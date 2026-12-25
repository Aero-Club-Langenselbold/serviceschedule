package de.ct.manager.schedule.operations;

import java.time.Instant;

import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import de.ct.manager.schedule.tenant.AbstractTenantEntity;
import de.ct.manager.schedule.user.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

/** A document for the flight directors (manual, how-to), uploaded in the operations settings (V4.45); the file is in {@link OperationsDocumentContent}. */
@Entity
@Table(name = "operations_document")
@Data
@EqualsAndHashCode(callSuper = true)
public class OperationsDocument extends AbstractTenantEntity {

    @Column(length = 200, nullable = false)
    private String title;

    @Column(name = "file_name", length = 255)
    private String fileName;

    @Column(name = "content_type", length = 100, nullable = false)
    private String contentType;

    @Column(name = "size_bytes", nullable = false)
    private long sizeBytes;

    @Column(nullable = false)
    private int position;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "uploaded_by_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private User uploadedBy;

    @Column(name = "uploaded_at", nullable = false)
    private Instant uploadedAt = Instant.now();
}
