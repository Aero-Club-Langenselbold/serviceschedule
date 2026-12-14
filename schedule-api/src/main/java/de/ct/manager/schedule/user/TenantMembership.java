package de.ct.manager.schedule.user;

import java.time.Instant;
import java.util.HashSet;
import java.util.Set;

import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import de.ct.manager.schedule.tenant.AbstractTenantEntity;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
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

/**
 * An account as member of a club: everything about a user that belongs to the club. Other clubs have their own
 * membership of the same account, the {@link User} only holds the identity. At most one per account and club: it stays
 * with the name when it ends and is taken up again when the member comes back.
 */
@Entity
@Table(name = "tenant_membership", uniqueConstraints = {
        @UniqueConstraint(name = "tenant_membership_unique", columnNames = { "tenant_id", "user_id" })
})
@Data
@EqualsAndHashCode(callSuper = true)
public class TenantMembership extends AbstractTenantEntity {

    private static final long serialVersionUID = 1L;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, updatable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private User user;

    /** Roles in the club: ROLE_USER and ROLE_ADMIN; the platform role is {@link User#isSuperAdmin()}. */
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "tenant_membership_role", joinColumns = @JoinColumn(name = "membership_id"))
    @OnDelete(action = OnDeleteAction.CASCADE)
    @Column(name = "role", length = 30, nullable = false)
    @Enumerated(EnumType.STRING)
    private Set<UserRole> roles = new HashSet<>();

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "tenant_membership_permission", joinColumns = @JoinColumn(name = "membership_id"))
    @OnDelete(action = OnDeleteAction.CASCADE)
    @Column(name = "permission", length = 50, nullable = false)
    @Enumerated(EnumType.STRING)
    private Set<UserPermission> permissions = new HashSet<>();

    /**
     * BCrypt hash of a password that only opens this club: of somebody who joined with an account of another club without
     * its password (a hash of no password for who came through Vereinsflieger). {@code null}: the password of the account
     * counts.
     */
    @Column(name = "password", length = 128)
    @ToString.Exclude
    private String password;

    /** The club added the member (import, users page), who has not signed in yet; see {@link MemberAccounts}. */
    @Column(name = "pending", nullable = false)
    @ColumnDefault("false")
    private boolean pending;

    @Column(name = "kiosk_pin", length = 128)
    @ToString.Exclude
    private String kioskPin;

    /** Last known participant name, kept so records of a former member still show who it was. */
    @Column(name = "display_name", length = 110)
    private String displayName;

    /** Set when the membership ended; the row stays so records keep the name of their author. */
    @Column(name = "deleted_at")
    private Instant deletedAt;

    public TenantMembership() {
    }

    public TenantMembership(User user) {
        this.user = user;
    }

    public boolean isActive() {
        return deletedAt == null;
    }

    /**
     * Whether password and admin access of the account open this club. Not before the member proved both: that they are the
     * one the club means (key, link) and that the account is theirs. Somebody else may have made it, with an administrator
     * of another club who knows its password. Super administrators vouch for themselves.
     */
    public boolean isOpenToAccount() {
        return isActive() && (user.isSuperAdmin() || (!pending && password == null));
    }

    public boolean isAdmin() {
        return isActive() && roles.contains(UserRole.ROLE_ADMIN);
    }

    /**
     * The name to show when no participant is linked: the last known participant name, else the username; null for a
     * former member nobody knows the name of (the UI shows "unknown user").
     */
    public String fallbackName() {
        if (displayName != null) {
            return displayName;
        }
        return isActive() ? user.getUsername() : null;
    }
}
