package de.ct.manager.schedule.service;

import java.util.List;
import java.util.Set;

import org.hibernate.annotations.ColumnDefault;

import com.fasterxml.jackson.annotation.JsonIgnore;

import de.ct.manager.schedule.participant.ParticipantServiceEntity;
import de.ct.manager.schedule.util.AbstractPersistentEntity;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Entity
@Table(name = "service")
@Data
public class Service extends AbstractPersistentEntity {

    /** The former fixed age of the plan generation; default for new services and for requests without an age. */
    public static final int DEFAULT_MINIMUM_AGE = 18;
    public static final int MAX_MINIMUM_AGE = 99;

    @Column(length = 150)
    @NotBlank
    @NotNull
    private String servicename;

    @Column
    private boolean addAtImport;

    /**
     * From this age a member may do the service alone and accompany younger members; younger members are only
     * assigned to dates with at least two people, together with somebody of this age (see the plan generation).
     */
    @Column(name = "minimum_age", nullable = false)
    @ColumnDefault("18")
    private Integer minimumAge = DEFAULT_MINIMUM_AGE;

    @OneToMany(mappedBy = "service", fetch = FetchType.LAZY, orphanRemoval = true, cascade = CascadeType.ALL)
    private Set<ServiceSettings> settings;

    @JsonIgnore
    @OneToMany(mappedBy = "service", fetch = FetchType.LAZY, orphanRemoval = true, cascade = CascadeType.ALL)
    private List<ServiceDate> serviceDates;

    @JsonIgnore
    @OneToMany(mappedBy = "service", cascade = CascadeType.ALL, orphanRemoval = true)
    private Set<ParticipantServiceEntity> participantServices;

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        if (!super.equals(o)) return false;

        Service service = (Service) o;

        return servicename.equals(service.servicename) && getId().equals(service.getId());
    }

    @Override
    public int hashCode() {
        int result = super.hashCode();
        result = 31 * result + servicename.hashCode();
        return result;
    }

    @Override
    public String toString() {
        return "Service{" +
            "id=" + getId() +
            ", servicename='" + servicename + '\'' +
            ", minimumAge=" + minimumAge +
            '}';
    }
}
