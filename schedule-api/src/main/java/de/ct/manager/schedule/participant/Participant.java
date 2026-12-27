package de.ct.manager.schedule.participant;

import java.time.LocalDate;
import java.time.Period;
import java.util.ArrayList;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnore;

import de.ct.manager.schedule.plan.PlanEntry;
import de.ct.manager.schedule.service.Service;
import de.ct.manager.schedule.tenant.AbstractTenantEntity;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Entity
@Table(name = "participant")
@Data
@EqualsAndHashCode(callSuper = true)
public class Participant extends AbstractTenantEntity {

    public static final int PHONE_LENGTH = 50;

    @Column(length = 50)
    @NotBlank
    @NotNull
    private String firstname;

    @Column(length = 50)
    @NotBlank
    @NotNull
    private String lastname;

    @Column(length = 150)
    @NotBlank
    @NotNull
    private String email;

    @Column
    @NotNull
    private LocalDate dateOfBirth;

    /** Actual member status of the club (Vereinsflieger "Mitgliedsstatus", e.g. "Aktiv"); see {@link MemberStatus}. */
    @Column(name = "member_status", length = MemberStatus.NAME_LENGTH)
    @Size(max = MemberStatus.NAME_LENGTH)
    private String memberStatus;

    /** Default answer on the plans overriding the one of the member status; {@code null} = the one of the status. */
    @Enumerated(EnumType.STRING)
    @Column(name = "availability_override", length = 15)
    private DefaultAvailability availabilityOverride;

    /**
     * Default answer the member has (override, else the one of the status); only set for responses
     * ({@link MemberStatusService#withDefaultAvailability}), never stored.
     */
    @Transient
    @EqualsAndHashCode.Exclude
    private DefaultAvailability defaultAvailability;

    /** Mobile number as Vereinsflieger or somebody spells it; notifications go there by WhatsApp ({@code WhatsAppNotifier}). */
    @Column(name = "mobile_number", length = PHONE_LENGTH)
    @Size(max = PHONE_LENGTH)
    private String mobileNumber;

    /** Landline number. */
    @Column(name = "phone_number", length = PHONE_LENGTH)
    @Size(max = PHONE_LENGTH)
    private String phoneNumber;

    @Column(length = 36)
    private String registrationKey;

    /** Entry date into the club (Eintrittsdatum), read from Vereinsflieger at the import; optional. */
    @Column(name = "member_since")
    private LocalDate memberSince;

    @OneToMany(mappedBy = "participant", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<ParticipantServiceEntity> participantServices = new ArrayList<>();

    @JsonIgnore
    @OneToMany(mappedBy = "participant", fetch = FetchType.LAZY, orphanRemoval = true)
    private List<DateParticipantAvailability> availabilities = new ArrayList<>();

    @JsonIgnore
    @OneToMany(mappedBy = "participant", fetch = FetchType.LAZY, orphanRemoval = true)
    private List<PlanEntry> planEntries = new ArrayList<>();

    /** On the service plans: at least one service. */
    @JsonIgnore
    public boolean isOnSchedule() {
        return participantServices != null && !participantServices.isEmpty();
    }

    public String getFullname() {
        return lastname + ", " + firstname;
    }

    public List<Service> getServices() {
        return participantServices.stream()
            .map(ParticipantServiceEntity::getService)
            .toList();
    }

    public void addService(Service service) {
        ParticipantServiceEntity participantServiceEntity = new ParticipantServiceEntity(this, service);
        this.participantServices.add(participantServiceEntity);
    }

    /** Adds a service with the range of services per plan. */
    public void addService(Service service, int minAssignments, Integer maxAssignments) {
        this.participantServices.add(new ParticipantServiceEntity(this, service, minAssignments, maxAssignments));
    }

    /** The assignment of the service (with its range), if the member has it. */
    @JsonIgnore
    public java.util.Optional<ParticipantServiceEntity> serviceSetting(Service service) {
        return participantServices.stream()
            .filter(ps -> ps.getService().equals(service))
            .findFirst();
    }

    public void setServices(List<Service> services) {
        this.participantServices.clear();
        if (services != null) {
            for (Service service : services) {
                ParticipantServiceEntity participantServiceEntity = new ParticipantServiceEntity(this, service);
                this.participantServices.add(participantServiceEntity);
            }
        }
    }

    @JsonIgnore
    public int getAgeAtDate(LocalDate date) {
        return Period.between(dateOfBirth, date).getYears();
    }

    @Override
    public String toString() {
        return "Participant{" +
            "id=" + getId() +
            ", firstname='" + firstname + '\'' +
            ", lastname='" + lastname + '\'' +
            ", email='" + email + '\'' +
            ", dateOfBirth=" + dateOfBirth +
            ", memberStatus=" + memberStatus +
            '}';
    }

    public boolean equalsForDiff(Participant other) {
        return changedFields(other).isEmpty();
    }

    /**
     * The fields an import ({@code other}) would change: {@code firstname}, {@code lastname}, {@code email},
     * {@code dateOfBirth}, {@code mobileNumber}, {@code phoneNumber}, {@code memberSince}, {@code memberStatus},
     * {@code services}. A phone number, entry date or member status the import does not know ({@code null}) is no change; the member status is compared ignoring case and spaces.
     */
    public List<String> changedFields(Participant other) {
        List<String> fields = new ArrayList<>();
        if (!getFirstname().equals(other.getFirstname())) {
            fields.add("firstname");
        }
        if (!getLastname().equals(other.getLastname())) {
            fields.add("lastname");
        }
        if (!getEmail().equals(other.getEmail())) {
            fields.add("email");
        }
        if (!getDateOfBirth().equals(other.getDateOfBirth())) {
            fields.add("dateOfBirth");
        }
        if (other.getMobileNumber() != null && !other.getMobileNumber().equals(getMobileNumber())) {
            fields.add("mobileNumber");
        }
        if (other.getPhoneNumber() != null && !other.getPhoneNumber().equals(getPhoneNumber())) {
            fields.add("phoneNumber");
        }
        if (other.getMemberSince() != null && !other.getMemberSince().equals(getMemberSince())) {
            fields.add("memberSince");
        }
        if (other.getMemberStatus() != null && !MemberStatus.key(other.getMemberStatus()).equals(MemberStatus.key(getMemberStatus()))) {
            fields.add("memberStatus");
        }
        if (getServices().size() != other.getServices().size() || !getServices().stream().allMatch(service -> other.getServices().contains(service))) {
            fields.add("services");
        }
        return fields;
    }
}
