package de.ct.manager.schedule.settings;

import de.ct.manager.schedule.tenant.AbstractTenantEntity;

import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Entity
@Table(name = "selected_state",
        uniqueConstraints = @UniqueConstraint(name = "selected_state_tenant_unique", columnNames = { "tenant_id" }))
@Data
@EqualsAndHashCode(callSuper = true)
public class SelectedState extends AbstractTenantEntity {

    @OneToOne(fetch = FetchType.LAZY)
    public Country country;

    @OneToOne(fetch = FetchType.LAZY)
    public State state;
}
