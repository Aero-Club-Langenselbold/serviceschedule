package de.ct.manager.schedule.event;

import java.util.HashSet;
import java.util.Set;

import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import de.ct.manager.schedule.participant.MemberStatus;
import de.ct.manager.schedule.tenant.AbstractTenantEntity;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * The settings of the events, one row per club; a new object has the defaults of clubs that never saved them: nobody
 * votes (the bylaws decide who may), no waiting period, no rule for the youth, events are deleted after 90 days.
 */
@Entity
@Table(name = "club_event_setting",
        uniqueConstraints = @UniqueConstraint(name = "club_event_setting_tenant_unique", columnNames = { "tenant_id" }))
@Data
@EqualsAndHashCode(callSuper = true)
public class ClubEventSetting extends AbstractTenantEntity {

    public static final int DEFAULT_RETENTION_DAYS = 90;

    /** Days until an ended meeting is deleted; {@code null}: never. */
    @Column(name = "retention_days")
    private Integer retentionDays = DEFAULT_RETENTION_DAYS;

    /** The same for activities, from their end or last change; {@code null}: never, so the board of last year is still there. */
    @Column(name = "activity_retention_days")
    private Integer activityRetentionDays;

    /** Months of membership until a member may vote. */
    @ColumnDefault("0")
    @Column(name = "waiting_months", nullable = false)
    private int waitingMonths;

    /** From this age on a member no longer belongs to the youth; {@code null}: no rule for the youth. */
    @Column(name = "youth_age")
    private Integer youthAge;

    @Enumerated(EnumType.STRING)
    @ColumnDefault("'JOINT'")
    @Column(name = "youth_vote", length = 10, nullable = false)
    private YouthVote youthVote = YouthVote.JOINT;

    /** Where the club tells how it processes personal data. */
    @Column(name = "privacy_url", length = 2048)
    private String privacyUrl;

    /** The member statuses with the right to vote, compared with {@link MemberStatus#key}. */
    @ElementCollection
    @CollectionTable(name = "club_event_voting_status", joinColumns = @JoinColumn(name = "setting_id"))
    @OnDelete(action = OnDeleteAction.CASCADE)
    @Column(name = "name", length = MemberStatus.NAME_LENGTH, nullable = false)
    private Set<String> votingStatuses = new HashSet<>();
}
