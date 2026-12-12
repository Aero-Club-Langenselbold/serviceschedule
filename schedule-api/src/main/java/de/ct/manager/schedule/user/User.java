package de.ct.manager.schedule.user;

import java.time.Instant;
import java.util.HashSet;
import java.util.Set;

import org.hibernate.envers.Audited;
import org.hibernate.envers.NotAudited;

import de.ct.manager.schedule.util.AbstractPersistentEntity;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

@Entity
@Audited
@Table(name = "auth_user", uniqueConstraints = {
        @UniqueConstraint(columnNames = "username")
})
@Data
@EqualsAndHashCode(callSuper = true)
public class User extends AbstractPersistentEntity {

    @ManyToMany(fetch = FetchType.EAGER)
    @JoinTable(
            name = "auth_user_roles",
            joinColumns = @JoinColumn(name = "user_id"),
            inverseJoinColumns = @JoinColumn(name = "role_id")
    )
    @NotAudited
    private Set<Role> roles = new HashSet<>();

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "auth_user_permissions", joinColumns = @JoinColumn(name = "user_id"))
    @Column(name = "permission", length = 50, nullable = false)
    @Enumerated(EnumType.STRING)
    @NotAudited
    private Set<UserPermission> permissions = new HashSet<>();

    @Column(length = 50, unique = true)
    @NotBlank
    @Email
    private String username;

    @Column(length = 128)
    @NotBlank
    private String password;

    @Column(name = "kiosk_pin", length = 128)
    @NotAudited
    @ToString.Exclude
    private String kioskPin;

    /** Secret of the authenticator app, encrypted ({@code AdminAccessService}); set = the account has an admin access. */
    @Column(name = "totp_secret", length = 255)
    @NotAudited
    @ToString.Exclude
    private String totpSecret;

    /** The 30 second step of the last accepted one-time code: every code works once. */
    @Column(name = "totp_last_step")
    @NotAudited
    private Long totpLastStep;

    /** Last known participant name, kept so records of a deleted user still show who it was. */
    @Column(name = "display_name", length = 110)
    @NotAudited
    private String displayName;

    /** Set when the user was deleted (anonymised); the row stays so records referencing it keep their author. */
    @Column(name = "deleted_at")
    @NotAudited
    private Instant deletedAt;

    public User() {
    }

    public User(String username, String password) {
        this.username = username;
        this.password = password;
    }

    public boolean isDeleted() {
        return deletedAt != null;
    }

    /**
     * The name to show when no participant is linked: the last known participant name, else the username; null for a
     * deleted user nobody knows the name of (the UI shows "unknown user").
     */
    public String fallbackName() {
        if (displayName != null) {
            return displayName;
        }
        return isDeleted() ? null : username;
    }
}
