package de.ct.manager.schedule.participant;

import com.fasterxml.jackson.annotation.JsonIgnore;

import de.ct.manager.schedule.service.Service;
import de.ct.manager.schedule.tenant.AbstractTenantEntity;
import de.ct.manager.schedule.tenant.CurrentTenant;
import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.TenantId;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

@Data
@Entity
@Table(name = "participant_service")
@NoArgsConstructor
public class ParticipantServiceEntity {
    @EmbeddedId
    private ParticipantServiceId id = new ParticipantServiceId();

    @JsonIgnore
    @ManyToOne
    @MapsId("participantId")
    @JoinColumn(name = "participant_id")
    private Participant participant;

    @ManyToOne
    @MapsId("serviceId")
    @JoinColumn(name = "service_id")
    private Service service;

    /** The club, see {@link AbstractTenantEntity}. */
    @TenantId
    @ColumnDefault("'" + CurrentTenant.LANGENSELBOLD + "'")
    @Column(name = "tenant_id", length = 36, nullable = false, updatable = false)
    @JsonIgnore
    @EqualsAndHashCode.Exclude
    @ToString.Exclude
    @Setter(AccessLevel.NONE)
    private String tenantId;

    /** Highest minimum and maximum that can be set. */
    public static final int LIMIT = 99;

    /** Services of this kind the member should get per plan at least (0–99). */
    @Column(name = "min_assignments", nullable = false)
    @ColumnDefault("0")
    private int minAssignments;

    /**
     * Services of this kind the member gets per plan at most, also when asking for more (min–99); {@code null} = no
     * limit. 0 (then also the minimum) = no automatic assignment, only when the member asks for the service, then
     * without limit.
     */
    @Column(name = "max_assignments")
    private Integer maxAssignments;

    /** A new service of a member: no minimum, no limit (like the former automatic assignment without limits). */
    public ParticipantServiceEntity(Participant participant, Service service) {
        this(participant, service, 0, null);
    }

    public ParticipantServiceEntity(Participant participant, Service service, int minAssignments, Integer maxAssignments) {
        this.participant = participant;
        this.service = service;
        this.id = new ParticipantServiceId(participant.getId(), service.getId());
        this.minAssignments = minAssignments;
        this.maxAssignments = maxAssignments;
    }

    /** Assigned automatically by the generation: every range except 0/0 (only on request). */
    @JsonIgnore
    public boolean isAutoAssign() {
        return maxAssignments == null || maxAssignments > 0;
    }

    /**
     * Whether {@code assigned} services of this kind reached the maximum, so no further one may be added, also not on
     * request. Only on request (0/0) there is no limit.
     */
    public boolean isFull(int assigned) {
        return maxAssignments != null && maxAssignments > 0 && assigned >= maxAssignments;
    }

    /** Whether minimum and maximum are a valid range: {@code 0 ≤ min ≤ max ≤ 99}, no maximum = no limit. */
    @JsonIgnore
    public boolean isValidRange() {
        return minAssignments >= 0 && minAssignments <= LIMIT
            && (maxAssignments == null || (maxAssignments >= minAssignments && maxAssignments <= LIMIT));
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        ParticipantServiceEntity that = (ParticipantServiceEntity) o;
        return id.equals(that.id);
    }

    @Override
    public int hashCode() {
        return id.hashCode();
    }
}
