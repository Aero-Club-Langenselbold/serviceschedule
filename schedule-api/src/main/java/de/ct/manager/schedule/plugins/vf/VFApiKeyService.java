package de.ct.manager.schedule.plugins.vf;

import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import de.ct.manager.schedule.authentication.LoginRequest;
import lombok.extern.slf4j.Slf4j;

/**
 * Administrators set and remove the Vereinsflieger API key and maintain the security question of the Vereinsflieger
 * sign in. A new key is stored only after a test sign in at Vereinsflieger with it and the administrator's own
 * Vereinsflieger account, so a wrong key cannot lock everybody out, and only once the security question is set.
 */
@Service
@Slf4j
public class VFApiKeyService {

    private final VFApiKeyStore store;
    private final VFConnector connector;

    public VFApiKeyService(VFApiKeyStore store, VFConnector connector) {
        this.store = store;
        this.connector = connector;
    }

    public VFApiKeyStatus status() {
        return new VFApiKeyStatus(store.source(), store.canStore(), store.isUnreadable(),
                store.securityQuestion().orElse(null), store.securityAnswer().orElse(null));
    }

    /** Sets the security question and its answer (both required, so they cannot be removed while a key is set). */
    public VFApiKeyStatus saveSecurityQuestion(VFSecurityQuestionRequest request, String username) {
        store.storeSecurityQuestion(request.question(), request.answer());
        log.info("Security question of the Vereinsflieger sign in changed by {}", username);
        return status();
    }

    /**
     * Checks the key with a test sign in and stores it. {@code 409} without encryption key, {@code 428} without security
     * question (both before anything is sent to Vereinsflieger), {@code 400} if the sign in
     * fails or the Vereinsflieger account is not the one of the administrator ({@code username}), {@code 502} if
     * Vereinsflieger cannot be reached.
     */
    public VFApiKeyStatus save(VFApiKeyRequest request, String username) {
        if (!store.canStore()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "No encryption key configured, the API key cannot be stored");
        }
        if (!store.hasSecurityQuestion()) {
            throw new ResponseStatusException(HttpStatus.PRECONDITION_REQUIRED, "Set the security question before the API key");
        }
        String apiKey = request.apiKey().trim();
        VFUserResponse user;
        try {
            user = connector.verify(apiKey, new LoginRequest(request.username().trim(), request.password(), request.authSecret(), null));
        } catch (BadCredentialsException e) {
            log.warn("Test sign in with a new Vereinsflieger API key failed for {}", username);
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The test sign in at Vereinsflieger failed");
        } catch (ResponseStatusException e) {
            throw e;
        } catch (RuntimeException e) {
            log.error("Vereinsflieger not reachable while checking a new API key: {}", e.getMessage());
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Vereinsflieger cannot be reached");
        }
        // the administrator has to be able to sign in again with the new key
        if (!user.getEmail().trim().equalsIgnoreCase(username)) {
            log.warn("Test sign in with a new Vereinsflieger API key by {} returned another account", username);
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The Vereinsflieger account does not belong to the signed in user");
        }
        store.store(apiKey);
        log.info("Vereinsflieger API key changed by {}", username);
        return status();
    }

    public VFApiKeyStatus remove(String username) {
        store.remove();
        log.info("Vereinsflieger API key removed by {}", username);
        return status();
    }
}
