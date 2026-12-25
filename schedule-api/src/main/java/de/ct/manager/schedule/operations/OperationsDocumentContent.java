package de.ct.manager.schedule.operations;

import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import de.ct.manager.schedule.tenant.AbstractTenantEntity;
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

/** The file of an {@link OperationsDocument}. */
@Entity
@Table(name = "operations_document_content")
@Data
@EqualsAndHashCode(callSuper = true)
public class OperationsDocumentContent extends AbstractTenantEntity {

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "document_id", nullable = false, unique = true)
    @OnDelete(action = OnDeleteAction.CASCADE)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private OperationsDocument document;

    /** bytea in PostgreSQL; the length only matters for the schema Hibernate creates in the tests (H2). */
    @Basic(fetch = FetchType.LAZY)
    @Column(nullable = false, length = OperationsDocuments.MAX_BYTES)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private byte[] data;
}
