package de.ct.manager.schedule.event;

import de.ct.manager.schedule.tenant.AbstractTenantEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** A type of activity the club names in the settings, e.g. "Fliegerlager" or "Fest". */
@Entity
@Table(name = "club_event_type", uniqueConstraints = @UniqueConstraint(name = "club_event_type_name_unique", columnNames = { "tenant_id", "name" }))
@Data
@EqualsAndHashCode(callSuper = true)
public class ClubEventType extends AbstractTenantEntity {

    public static final int NAME_LENGTH = 100;

    @Column(length = NAME_LENGTH, nullable = false)
    private String name;

    @Column(nullable = false)
    private int position;
}
