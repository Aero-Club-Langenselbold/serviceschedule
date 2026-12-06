package de.ct.manager.schedule.winch;

import java.util.Arrays;
import java.util.List;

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

/** A question the winch driver answers when recording an incident of a type, e.g. "Was the rope break fixed?". */
@Entity
@Table(name = "winch_incident_question")
@Data
@EqualsAndHashCode(callSuper = true)
public class WinchIncidentQuestion extends AbstractPersistentEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "type_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private WinchIncidentType type;

    @Column(nullable = false)
    private int position;

    @Column(length = 300, nullable = false)
    private String question;

    @Enumerated(EnumType.STRING)
    @Column(name = "answer_type", length = 20, nullable = false)
    private WinchAnswerType answerType;

    /** The choices of a CHOICE question, one per line; null for the other answer types. */
    @Column(length = 2000)
    private String options;

    /** A required question has to be answered before the incident can be recorded. */
    @Column(nullable = false)
    private boolean required = true;

    public List<String> optionList() {
        return options == null ? List.of() : Arrays.stream(options.split("\n")).filter(option -> !option.isBlank()).toList();
    }
}
