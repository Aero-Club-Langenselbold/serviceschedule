package de.ct.manager.schedule.winch;

import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import de.ct.manager.schedule.util.AbstractPersistentEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

/**
 * The answer to a question of an incident. Question text and answer type are kept, so it still reads when the question
 * is changed or removed (question null).
 */
@Entity
@Table(name = "winch_incident_answer")
@Data
@EqualsAndHashCode(callSuper = true)
public class WinchIncidentAnswer extends AbstractPersistentEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "incident_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private WinchIncident incident;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "question_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private WinchIncidentQuestion questionRef;

    @Column(nullable = false)
    private int position;

    @Column(length = 300, nullable = false)
    private String question;

    @Enumerated(EnumType.STRING)
    @Column(name = "answer_type", length = 20, nullable = false)
    private WinchAnswerType answerType;

    /** YES/NO for yes-no questions, otherwise the text, number or option as entered. */
    @Column(length = 1000, nullable = false)
    private String answer;
}
