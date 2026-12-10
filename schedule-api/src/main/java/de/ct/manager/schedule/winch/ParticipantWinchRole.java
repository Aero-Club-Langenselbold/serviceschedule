package de.ct.manager.schedule.winch;

import java.time.Instant;

import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import de.ct.manager.schedule.participant.Participant;
import de.ct.manager.schedule.user.User;
import de.ct.manager.schedule.util.AbstractPersistentEntity;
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

/** A role of a member in the winch training. Kept apart from the participant, so saving a member never touches it. */
@Entity
@Table(name = "participant_winch_role", uniqueConstraints = @UniqueConstraint(columnNames = { "participant_id", "role" }))
@Data
@EqualsAndHashCode(callSuper = true)
public class ParticipantWinchRole extends AbstractPersistentEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "participant_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private Participant participant;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private WinchRole role;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "granted_by_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private User grantedBy;

    @Column(nullable = false)
    private Instant grantedAt = Instant.now();

    /**
     * Only students: corrections of the totals set by administrators (taken over from an earlier system or reset), total =
     * offset + what the winch book holds. Negative after a reset.
     */
    @ColumnDefault("0")
    @Column(nullable = false)
    private int launchOffset;

    @ColumnDefault("0")
    @Column(nullable = false)
    private int dayOffset;

    /** When and by whom the totals were set last, null: never. */
    private Instant totalsSetAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "totals_set_by_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private User totalsSetBy;
}
