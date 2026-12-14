package de.ct.manager.schedule.request;

import java.time.Instant;

import com.fasterxml.jackson.annotation.JsonIgnore;

import de.ct.manager.schedule.user.User;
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
import lombok.ToString;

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

    /**
     * The account that wrote it: the owner. Not a member, because the bug list is shared by all clubs and members belong
     * to one. Never part of an answer.
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "author_user_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    @JsonIgnore
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private User authorUser;

    /** The club it was written in, only to show and filter. */
    @Column(name = "tenant_id", length = 36)
    @JsonIgnore
    private String tenantId;

    /** Name of the author when writing it. */
    @Column(name = "author_name", length = 110)
    private String authorName;

    /** Name of the club, only for super administrators and only with several clubs; ignored when sent. */
    @Transient
    private String clubName;

    @Column
    private Instant createdAt = Instant.now();

    /**
     * Whether the caller may edit and delete the request: its author (owner) and super administrators. Set by
     * {@link RequestService} on every answer, ignored when sent.
     */
    @Transient
    private boolean editable;
}
