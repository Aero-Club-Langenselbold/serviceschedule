package de.ct.manager.schedule.flightprep.planning;

import java.time.Instant;

import org.hibernate.annotations.ColumnDefault;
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

/** A planned route. It belongs to its member; others only see it while it is {@link #shared}. */
@Entity
@Table(name = "flight_prep_route")
@Data
@EqualsAndHashCode(callSuper = true)
public class FlightRoute extends AbstractTenantEntity {

    private static final long serialVersionUID = 1L;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, updatable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    @EqualsAndHashCode.Exclude
    @ToString.Exclude
    private User user;

    @Column(name = "name", length = RouteDtos.NAME_LENGTH, nullable = false)
    private String name;

    @ColumnDefault("false")
    @Column(name = "shared", nullable = false)
    private boolean shared;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    /** JSON of {@link RouteDtos.RouteContent}. */
    @Column(name = "content", columnDefinition = "TEXT", nullable = false)
    @ToString.Exclude
    private String content;
}
