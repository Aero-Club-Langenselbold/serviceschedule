package de.ct.manager.schedule.user;

import java.time.Instant;

import org.hibernate.annotations.ColumnDefault;
import org.hibernate.envers.Audited;
import org.hibernate.envers.NotAudited;

import de.ct.manager.schedule.util.AbstractPersistentEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

/** An account: who signs in, whatever clubs they belong to (see {@link TenantMembership}). */
@Entity
@Audited
@Table(name = "auth_user", uniqueConstraints = {
        @UniqueConstraint(columnNames = "username")
})
@Data
@EqualsAndHashCode(callSuper = true)
public class User extends AbstractPersistentEntity {

    @Column(length = 50, unique = true)
    @NotBlank
    @Email
    private String username;

    @Column(length = 128)
    @NotBlank
    private String password;

    /** Secret of the authenticator app, encrypted ({@code AdminAccessService}); set = the account has an admin access. */
    @Column(name = "totp_secret", length = 255)
    @NotAudited
    @ToString.Exclude
    private String totpSecret;

    /** The 30 second step of the last accepted one-time code: every code works once. */
    @Column(name = "totp_last_step")
    @NotAudited
    private Long totpLastStep;

    /**
     * Super administrator of the platform ({@link UserRole#ROLE_SUPER_ADMIN}), whatever clubs the account belongs to.
     * Everything about the account in a club is in its {@link TenantMembership}.
     */
    @Column(name = "super_admin", nullable = false)
    @ColumnDefault("false")
    @NotAudited
    private boolean superAdmin;

    /** Whether notifications also reach them by WhatsApp, decided in the personal settings for every club at once. */
    @Column(name = "whatsapp_notifications", nullable = false)
    @ColumnDefault("true")
    @NotAudited
    private boolean whatsAppNotifications = true;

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
}
