package de.ct.manager.schedule.tenant;

import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.TenantId;

import com.fasterxml.jackson.annotation.JsonIgnore;

import de.ct.manager.schedule.util.AbstractPersistentEntity;
import jakarta.persistence.Column;
import jakarta.persistence.MappedSuperclass;
import lombok.AccessLevel;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.Setter;
import lombok.ToString;

/**
 * An entity that belongs to a club. Hibernate sets the club when it is saved and only ever finds the entities of the
 * {@link CurrentTenant}. Entities shared by all clubs extend {@link AbstractPersistentEntity} and are listed in
 * {@code TenantEntitiesUnitTest}.
 */
@MappedSuperclass
@Data
@EqualsAndHashCode(callSuper = true)
public abstract class AbstractTenantEntity extends AbstractPersistentEntity {

    private static final long serialVersionUID = 1L;

    // Not part of equals and hashCode: it is set on saving, when the entity may be in a set already.
    // The default is the one of V4.1__tenant_id.sql, as long as there is one club.
    @TenantId
    @ColumnDefault("'" + CurrentTenant.LANGENSELBOLD + "'")
    @Column(name = "tenant_id", length = 36, nullable = false, updatable = false)
    @JsonIgnore
    @EqualsAndHashCode.Exclude
    @ToString.Exclude
    @Setter(AccessLevel.NONE)
    private String tenantId;
}
