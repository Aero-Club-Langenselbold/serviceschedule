package de.ct.manager.schedule.event;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** An answer of a poll. The numbers are {@code null} until the result is established. */
@Embeddable
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PollOption {

    public static final int LABEL_LENGTH = 200;

    public enum Kind {
        YES, NO, ABSTAIN, CUSTOM
    }

    @Column(name = "id", length = 36, nullable = false, unique = true)
    private String id;

    @Enumerated(EnumType.STRING)
    @Column(length = 10, nullable = false)
    private Kind kind;

    /** Only for {@link Kind#CUSTOM}. */
    @Column(length = LABEL_LENGTH)
    private String label;

    /** All votes, the ones outside of the application included. */
    @Column(name = "votes")
    private Integer votes;

    /** The ones outside of the application; only for public polls, as a few ballots could give somebody away. */
    @Column(name = "external_votes")
    private Integer externalVotes;
}
