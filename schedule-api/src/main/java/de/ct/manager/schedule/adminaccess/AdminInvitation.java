package de.ct.manager.schedule.adminaccess;

import java.time.Instant;

import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import de.ct.manager.schedule.user.User;
import de.ct.manager.schedule.util.AbstractPersistentEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

/** A one-time link to set up or reset the admin access of an account. Only the hash of its token is stored. */
@Entity
@Table(name = "tenant_invitation",
        uniqueConstraints = @UniqueConstraint(name = "tenant_invitation_token", columnNames = "token_hash"),
        indexes = {
            @Index(name = "idx_tenant_invitation_user", columnList = "user_id"),
            @Index(name = "idx_tenant_invitation_created_by", columnList = "created_by_id"),
            @Index(name = "idx_tenant_invitation_tenant", columnList = "tenant_id")
        })
@Data
@EqualsAndHashCode(callSuper = true)
public class AdminInvitation extends AbstractPersistentEntity {

    public enum Purpose {
        /** Sets up an access, never changes an existing one. */
        ADMIN_SETUP,
        /** Replaces an existing access; only super administrators create it. */
        PASSWORD_RESET
    }

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private User user;

    /** ADMIN_SETUP: the club whose administrator gets the access; null for PASSWORD_RESET, which is about the account. */
    @Column(name = "tenant_id", length = 36)
    private String tenantId;

    @Enumerated(EnumType.STRING)
    @Column(name = "purpose", length = 20, nullable = false)
    private Purpose purpose;

    @Column(name = "token_hash", length = 64, nullable = false)
    @ToString.Exclude
    private String tokenHash;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private User createdBy;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "used_at")
    private Instant usedAt;
}
