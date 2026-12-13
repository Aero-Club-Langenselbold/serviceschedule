package de.ct.manager.schedule.achievement;

import java.time.Instant;

import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import de.ct.manager.schedule.tenant.AbstractTenantEntity;
import de.ct.manager.schedule.user.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

/** An achievement a user unlocked; at most one per user and achievement. */
@Entity
@Table(name = "user_achievement",
        uniqueConstraints = @UniqueConstraint(name = "user_achievement_unique", columnNames = { "tenant_id", "user_id", "achievement_key" }),
        indexes = {
            @Index(name = "idx_user_achievement_key", columnList = "achievement_key"),
            @Index(name = "idx_user_achievement_granted_by", columnList = "granted_by_id")
        })
@Data
@EqualsAndHashCode(callSuper = true)
public class UserAchievement extends AbstractTenantEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private User user;

    @Column(name = "achievement_key", length = 60, nullable = false)
    private String achievementKey;

    @Column(name = "unlocked_at", nullable = false)
    private Instant unlockedAt;

    /** When the user was shown the toast; null while it is still news. */
    @Column(name = "seen_at")
    private Instant seenAt;

    /** The administrator who granted it by hand; null when earned. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "granted_by_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private User grantedBy;
}
