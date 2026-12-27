package de.ct.manager.schedule.participant;

import java.time.LocalDate;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import de.ct.manager.schedule.plan.Plan;
import de.ct.manager.schedule.service.Service;
import de.ct.manager.schedule.tenant.AbstractTenantEntity;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

@Entity
@Data
@Table(name = "date_participant_availability")
@EqualsAndHashCode(callSuper = true)
@NoArgsConstructor
@AllArgsConstructor
public class DateParticipantAvailability extends AbstractTenantEntity {

    @Column
    @NotNull
    private LocalDate date;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "requested_service_id")
    private Service requestedService;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "participant_id")
    @OnDelete(action = OnDeleteAction.CASCADE)
    // every member reads the plans, so nothing but the name and the services; with the key anybody could register as them
    @JsonIgnoreProperties(value = { "registrationKey", "email", "dateOfBirth", "mobileNumber", "phoneNumber", "memberSince", "memberStatus", "availabilityOverride" }, allowSetters = true)
    private Participant participant;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "plan_id")
    private Plan plan;
}
