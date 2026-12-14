package de.ct.manager.schedule.adminaccess;

import java.time.Instant;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Requests and responses of the admin access; secrets are only part of them while an authenticator app is set up. */
public final class AdminAccessDtos {

    private AdminAccessDtos() {
    }

    public record SignInRequest(@NotBlank @Size(max = 100) String username, @NotBlank @Size(max = 200) String password,
            @NotBlank @Size(max = 10) String totp, @Size(max = 200) String invitation) {
    }

    /**
     * A new authenticator secret to scan or type in. {@code enrolment} is the same secret encrypted for this account; it
     * comes back with the first code, so nothing is stored before the app is proven to work.
     */
    public record Enrolment(String enrolment, String secret, String uri) {
    }

    public record SetupCheckRequest(@NotBlank @Size(max = 100) String token) {
    }

    /** {@code changeable} false: the link does not change the access of the account ({@code enrolment} is null then). */
    public record SetupInfo(String username, boolean reset, boolean changeable, Enrolment enrolment, String tenantId) {
    }

    public record SetupRequest(@NotBlank @Size(max = 100) String token, @NotBlank @Size(max = 200) String password,
            @NotBlank @Size(max = 1000) String enrolment, @NotBlank @Size(max = 10) String totp) {
    }

    /**
     * The own admin access: {@code passwordRequired} = the first setup needs the password the user signed in with;
     * {@code encryptionAvailable} false = no access can be set up.
     */
    public record AccessStatus(boolean eligible, boolean configured, boolean passwordRequired, boolean encryptionAvailable) {
    }

    /**
     * Sets up or changes the own access. With an existing access {@code currentPassword} and {@code currentTotp} are
     * required and only what is sent changes ({@code password} and/or {@code enrolment} with {@code totp}).
     */
    public record AccessRequest(@Size(max = 200) String password, @Size(max = 1000) String enrolment, @Size(max = 10) String totp,
            @Size(max = 200) String currentPassword, @Size(max = 10) String currentTotp) {
    }

    /** A new link: the token is returned once and never again. */
    public record InvitationResponse(String token, Instant expiresAt) {
    }
}
