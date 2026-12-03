package de.ct.manager.schedule.plugins.vf;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * A new Vereinsflieger API key together with the Vereinsflieger credentials of the administrator saving it: the key
 * is only stored after a successful test sign in with these credentials.
 */
public record VFApiKeyRequest(
        @NotBlank @Size(max = 100) @Pattern(regexp = "\\s*\\S+\\s*", message = "must not contain spaces") String apiKey,
        @NotBlank String username,
        @NotBlank String password,
        String authSecret) {

    @Override
    public String toString() {
        // never log the key or the password
        return "VFApiKeyRequest[username=" + username + "]";
    }
}
