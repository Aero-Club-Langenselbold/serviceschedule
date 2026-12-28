package de.ct.manager.schedule.event;

import java.time.Instant;

import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import de.ct.manager.schedule.participant.Participant;
import de.ct.manager.schedule.tenant.AbstractTenantEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

/**
 * A member who is invited to or takes part in an activity. Kept apart from {@link ClubEventAttendee}, which proves who was
 * at a meeting; this one goes with the member.
 */
@Entity
@Table(name = "club_event_registration",
        uniqueConstraints = @UniqueConstraint(name = "club_event_registration_unique", columnNames = { "event_id", "participant_id" }))
@Data
@EqualsAndHashCode(callSuper = true)
public class ClubEventRegistration extends AbstractTenantEntity {

    public static final int MAX_COMPANIONS = 20;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "event_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private ClubEvent event;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "participant_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private Participant participant;

    @Enumerated(EnumType.STRING)
    @Column(length = 10, nullable = false)
    private RegistrationStatus status = RegistrationStatus.INVITED;

    /** People who come along; they count for the maximum. */
    @ColumnDefault("0")
    @Column(nullable = false)
    private int companions;

    /** {@code null}: registered without being invited. */
    @Column(name = "invited_at")
    private Instant invitedAt;

    @Column(name = "answered_at")
    private Instant answeredAt;

    /** Who does not come brings nobody. */
    void answer(RegistrationStatus answer, int companions) {
        this.status = answer;
        this.companions = answer.isComing() ? companions : 0;
        this.answeredAt = Instant.now();
    }

    /** Places taken; only an acceptance takes any. */
    int places() {
        return status == RegistrationStatus.ACCEPTED ? 1 + companions : 0;
    }
}
