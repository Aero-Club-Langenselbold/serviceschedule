package de.ct.manager.schedule.event;

import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import de.ct.manager.schedule.participant.Participant;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;

/** Who brought a motion in: a member, whose name is kept when the member is deleted, or only a name (e.g. the board). */
@Embeddable
@Data
@NoArgsConstructor
@AllArgsConstructor
public class MotionMover {

    public static final int NAME_LENGTH = 150;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "participant_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private Participant participant;

    @Column(length = NAME_LENGTH, nullable = false)
    private String name;
}
