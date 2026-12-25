package de.ct.manager.schedule.operations;

import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import de.ct.manager.schedule.service.Service;
import de.ct.manager.schedule.tenant.AbstractTenantEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

/** A service that gives its members a role of the operations (V4.43); goes with the service. */
@Entity
@Table(name = "operations_role_service",
        uniqueConstraints = @UniqueConstraint(name = "operations_role_service_unique", columnNames = { "tenant_id", "role", "service_id" }))
@Data
@EqualsAndHashCode(callSuper = true)
public class OperationsRoleService extends AbstractTenantEntity {

    @Enumerated(EnumType.STRING)
    @Column(length = 30, nullable = false)
    private OperationsRole role;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "service_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private Service service;
}
