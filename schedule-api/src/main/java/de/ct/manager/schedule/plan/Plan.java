package de.ct.manager.schedule.plan;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.hibernate.annotations.ColumnDefault;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;

import de.ct.manager.schedule.service.Service;
import de.ct.manager.schedule.service.ServiceDate;
import de.ct.manager.schedule.tenant.AbstractTenantEntity;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Entity
@Table(name = "plan")
@Data
@EqualsAndHashCode(callSuper = true, exclude = "entries")
public class Plan extends AbstractTenantEntity {

    @Column(length = 50)
    @NotBlank
    @NotNull
    private String name;

    @Column(length = 255)
    private String description;

    @Column
    @NotNull
    private LocalDate dateFrom;

    @Column
    @NotNull
    private LocalDate dateUntil;

    @Column
    private boolean published;

    /** Closed by a schedule administrator ({@link PlanService#closePlan}): nothing about the plan changes any more. Never taken from a request. */
    @Column(nullable = false)
    @ColumnDefault("false")
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private boolean closed;

    @OneToMany(mappedBy = "plan", fetch = FetchType.LAZY, orphanRemoval = true, cascade = CascadeType.ALL)
    private Set<PlanEntry> entries = new HashSet<>();

    @OneToMany(mappedBy = "plan", fetch = FetchType.LAZY, orphanRemoval = true, cascade = CascadeType.ALL)
    private Set<ServiceDate> serviceDates = new HashSet<>();

    @JsonIgnore
    public List<Service> getAllServices() {
        return entries.stream()
            .map(PlanEntry::getService)
            .distinct()
            .sorted((service1, service2) -> service1.getServicename().compareToIgnoreCase(service2.getServicename()))
            .toList();
    }

    @JsonIgnore
    public List<LocalDate> getAllDates() {
        return entries.stream()
            .map(entry -> entry.getStartTime().toLocalDate())
            .distinct()
            .sorted()
            .toList();
    }
}
