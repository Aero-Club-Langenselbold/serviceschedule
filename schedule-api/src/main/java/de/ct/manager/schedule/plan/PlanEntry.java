package de.ct.manager.schedule.plan;

import java.time.LocalDate;
import java.time.LocalDateTime;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import de.ct.manager.schedule.participant.Participant;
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
import lombok.Data;
import lombok.EqualsAndHashCode;

@Entity
@Table(name = "plan_entry")
@Data
@EqualsAndHashCode(callSuper = true)
public class PlanEntry extends AbstractTenantEntity {

    @Column
    @NotNull
    private LocalDateTime startTime;

    @Column
    @NotNull
    private LocalDateTime endTime;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "service_id")
    private Service service;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "participant_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    // every member reads the plans, so nothing but the name and the services; with the key anybody could register as them
    @JsonIgnoreProperties(value = { "registrationKey", "email", "dateOfBirth", "mobileNumber", "phoneNumber", "memberSince", "memberStatus", "availabilityOverride" }, allowSetters = true)
    private Participant participant;

    /** Name of the participant once they were removed (participant is null then). */
    @Column(name = "participant_name", length = 110)
    private String participantName;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "plan_id")
    private Plan plan;

    /** Participant name for exports: the participant, else the name kept on removal, else null. */
    @JsonIgnore
    public String getDisplayName() {
        return participant != null ? participant.getFullname() : participantName;
    }

    public LocalDate getDate() {
        return startTime.toLocalDate();
    }

    @Override
    public String toString() {
        return "PlanEntry{" +
            "\r\n\tstartTime=" + startTime +
            "\r\n\tendTime=" + endTime +
            "\r\n\tservice=" + service.getServicename() +
            "\r\n\tparticipant=" + (participant != null ? participant.getEmail() : participantName) +
            "\r\n}";
    }
}
