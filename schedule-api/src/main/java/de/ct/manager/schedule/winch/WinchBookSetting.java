package de.ct.manager.schedule.winch;

import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import de.ct.manager.schedule.maintenance.MaintenanceAircraft;
import de.ct.manager.schedule.service.Service;
import de.ct.manager.schedule.tenant.AbstractTenantEntity;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** The settings of the winch book, one row per club. */
@Entity
@Table(name = "winch_book_setting",
        uniqueConstraints = @UniqueConstraint(name = "winch_book_setting_tenant_unique", columnNames = { "tenant_id" }))
@Data
@EqualsAndHashCode(callSuper = true)
public class WinchBookSetting extends AbstractTenantEntity {

    /** The equipment of the defect book that is the winch; null until a winch book administrator chooses it. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "defect_aircraft_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    private MaintenanceAircraft defectAircraft;

    /** The service of the winch drivers, needed by winch instructors; null until a winch book administrator chooses it. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "winch_driver_service_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    private Service winchDriverService;
}
