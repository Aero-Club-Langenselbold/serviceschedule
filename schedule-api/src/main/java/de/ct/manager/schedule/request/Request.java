package de.ct.manager.schedule.request;

import java.time.Instant;

import de.ct.manager.schedule.participant.Participant;
import de.ct.manager.schedule.util.AbstractPersistentEntity;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Entity
@Table(name = "request")
@Data
@EqualsAndHashCode(callSuper = true)
public class Request extends AbstractPersistentEntity {

    @Column(length = 255)
    private String headline;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(length = 15)
    private RequestType type = RequestType.BUG;

    @Enumerated(EnumType.STRING)
    @Column(length = 15)
    private RequestStatus status = RequestStatus.OPEN;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "participant_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    private Participant author;

    /** Name of the author once the participant was removed (author is null then). */
    @Column(name = "author_name", length = 110)
    private String authorName;

    @Column
    private Instant createdAt = Instant.now();

    /**
     * Whether the caller may edit and delete the request: its author (owner) and super administrators. Set by
     * {@link RequestService} on every answer, ignored when sent.
     */
    @Transient
    private boolean editable;
}
