package de.ct.manager.schedule.plugins.vf;

import java.util.Optional;

import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ResponseStatusException;

import de.ct.manager.schedule.settings.CommonSettings;
import de.ct.manager.schedule.settings.CommonSettingsRepository;
import de.ct.manager.schedule.settings.SettingConstants;
import de.ct.manager.schedule.tenant.CurrentTenant;
import de.ct.manager.schedule.util.SecretCipher;
import lombok.extern.slf4j.Slf4j;

/**
 * The Vereinsflieger API key and the security question of the Vereinsflieger sign in. Administrators store it encrypted in the common settings
 * ({@link SettingConstants#VF_API_KEY}); there is no fallback in the configuration. With a key the members sign in
 * through Vereinsflieger, without one locally. The security question (and its answer) is
 * required with a key: it is checked before anything is sent to Vereinsflieger.
 * <p>
 * The key never leaves the backend: only whether one is set and where it comes from.
 */
@Component
@Slf4j
public class VFApiKeyStore {

    public enum Source { DATABASE, NONE }

    private final CommonSettingsRepository commonSettingsRepository;
    private final SecretCipher cipher;
    private final CurrentTenant currentTenant;

    public VFApiKeyStore(CommonSettingsRepository commonSettingsRepository, SecretCipher cipher, CurrentTenant currentTenant) {
        this.commonSettingsRepository = commonSettingsRepository;
        this.cipher = cipher;
        this.currentTenant = currentTenant;
    }

    /**
     * Binds a key stored before the clubs (format v1) to its club. A key that cannot be read (other or missing encryption
     * key) stays as it is and is tried again at the next start.
     */
    @EventListener(ApplicationReadyEvent.class)
    @Transactional
    public void bindToClub() {
        commonSettingsRepository.findSettingByKey(SettingConstants.VF_API_KEY)
                .filter(setting -> StringUtils.hasText(setting.getSettingValue()) && !SecretCipher.isBoundToTenant(setting.getSettingValue()))
                .ifPresent(setting -> {
                    try {
                        encrypt(setting, decrypt(setting.getSettingValue()));
                        commonSettingsRepository.save(setting);
                        log.info("The stored Vereinsflieger API key is bound to its club now");
                    } catch (IllegalStateException e) {
                        log.error("The stored Vereinsflieger API key cannot be bound to its club: {}", e.getMessage());
                    }
                });
    }

    private void encrypt(CommonSettings setting, String apiKey) {
        setting.setSettingValue(cipher.encryptForTenant(apiKey, currentTenant.id(), SettingConstants.VF_API_KEY));
        setting.setLegacyValue(cipher.encrypt(apiKey, SettingConstants.VF_API_KEY));
    }

    private String decrypt(String stored) {
        return SecretCipher.isBoundToTenant(stored)
                ? cipher.decryptForTenant(stored, currentTenant.id(), SettingConstants.VF_API_KEY)
                : cipher.decrypt(stored, SettingConstants.VF_API_KEY);
    }

    /**
     * Whether a key is stored. It counts even if it cannot be decrypted (e.g. after the encryption key changed): the sign
     * in then fails instead of silently switching to local passwords.
     */
    public Source source() {
        return storedValue().isPresent() ? Source.DATABASE : Source.NONE;
    }

    /** Whether the members sign in through Vereinsflieger. */
    public boolean isEnabled() {
        return source() != Source.NONE;
    }

    /** Whether a stored key exists that cannot be decrypted with the configured encryption key. */
    public boolean isUnreadable() {
        return storedValue().map(value -> {
            try {
                decrypt(value);
                return false;
            } catch (IllegalStateException e) {
                return true;
            }
        }).orElse(false);
    }

    /** The key to send to Vereinsflieger; {@code 503} if a stored key cannot be decrypted. */
    public Optional<String> currentKey() {
        Optional<String> stored = storedValue();
        if (stored.isPresent()) {
            try {
                return Optional.of(decrypt(stored.get()));
            } catch (IllegalStateException e) {
                log.error("The stored Vereinsflieger API key cannot be decrypted: {}", e.getMessage());
                throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "The Vereinsflieger API key cannot be read");
            }
        }
        return Optional.empty();
    }

    /** Whether a key can be stored at all (an encryption key is configured). */
    public boolean canStore() {
        return cipher.isAvailable();
    }

    /** Stores the key encrypted; without encryption key {@code 409}. The caller checks the key first. */
    @Transactional
    public void store(String apiKey) {
        if (!cipher.isAvailable()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "No encryption key configured, the API key cannot be stored");
        }
        CommonSettings setting = commonSettingsRepository.findSettingByKey(SettingConstants.VF_API_KEY)
                .orElseGet(() -> new CommonSettings(SettingConstants.VF_API_KEY, null));
        encrypt(setting, apiKey);
        commonSettingsRepository.save(setting);
    }

    /** Removes the stored key: the members sign in locally again. */
    @Transactional
    public void remove() {
        commonSettingsRepository.findSettingByKey(SettingConstants.VF_API_KEY).ifPresent(commonSettingsRepository::delete);
    }

    /** The security question of the Vereinsflieger sign in, if set. */
    public Optional<String> securityQuestion() {
        return value(SettingConstants.SECURITY_QUESTION);
    }

    /** The answer to the security question, if set. */
    public Optional<String> securityAnswer() {
        return value(SettingConstants.SECURITY_ANSWER);
    }

    /** Whether question and answer are set: required for the Vereinsflieger sign in. */
    public boolean hasSecurityQuestion() {
        return securityQuestion().isPresent() && securityAnswer().isPresent();
    }

    /** Stores the security question and its answer (not secret enough to be encrypted: the members are told it). */
    @Transactional
    public void storeSecurityQuestion(String question, String answer) {
        storePlain(SettingConstants.SECURITY_QUESTION, question.trim());
        storePlain(SettingConstants.SECURITY_ANSWER, answer.trim());
    }

    private void storePlain(String key, String value) {
        CommonSettings setting = commonSettingsRepository.findSettingByKey(key).orElseGet(() -> new CommonSettings(key, null));
        setting.setSettingValue(value);
        commonSettingsRepository.save(setting);
    }

    private Optional<String> storedValue() {
        return commonSettingsRepository.findSettingByKey(SettingConstants.VF_API_KEY)
                .map(CommonSettings::getSettingValue)
                .filter(StringUtils::hasText);
    }

    private Optional<String> value(String key) {
        return commonSettingsRepository.findSettingByKey(key)
                .map(CommonSettings::getSettingValue)
                .filter(StringUtils::hasText)
                .map(String::trim);
    }
}
