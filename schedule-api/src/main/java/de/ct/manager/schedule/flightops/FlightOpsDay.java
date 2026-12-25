package de.ct.manager.schedule.flightops;

import java.time.LocalDate;

import de.ct.manager.schedule.tenant.AbstractTenantEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * A day of the flight operations (V4.47): what happened is in its {@link FlightOpsEvent events}, the day itself only
 * knows its date and whether the operations run.
 */
@Entity
@Table(name = "flight_ops_day")
@Data
@EqualsAndHashCode(callSuper = true)
public class FlightOpsDay extends AbstractTenantEntity {

    @Column(name = "ops_date", nullable = false)
    private LocalDate date;

    /** The last of STARTED, ENDED and AUTO_ENDED was STARTED; kept for the end of the day. */
    @Column(nullable = false)
    private boolean running;
}
