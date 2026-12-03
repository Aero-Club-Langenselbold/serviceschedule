package de.ct.manager.schedule.plugins.vf;

import java.util.Optional;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ResponseStatusException;

import de.ct.manager.schedule.settings.CommonSettings;
import de.ct.manager.schedule.settings.CommonSettingsRepository;
import de.ct.manager.schedule.settings.SettingConstants;
import de.ct.manager.schedule.util.SecretCipher;
import lombok.extern.slf4j.Slf4j;

/**
 * The Vereinsflieger API key and the security question of the Vereinsflieger sign in. Administrators store it encrypted in the common settings
 * ({@link SettingConstants#VF_API_KEY}); without it {@code vf.api.key} of the configuration is the fallback. With a key
 * the members sign in through Vereinsflieger, without one locally. The security question (and its answer) is
 * required with a key: it is checked before anything is sent to Vereinsflieger.
 * <p>
 * The key never leaves the backend: only whether one is set and where it comes from.
 */
@Component
@Slf4j
public class VFApiKeyStore {

    public enum Source { DATABASE, PROPERTIES, NONE }

    private final CommonSettingsRepository commonSettingsRepository;
    private final SecretCipher cipher;
    private final String propertyKey;

    public VFApiKeyStore(CommonSettingsRepository commonSettingsRepository, SecretCipher cipher,
            @Value("${vf.api.key:}") String propertyKey) {
        this.commonSettingsRepository = commonSettingsRepository;
        this.cipher = cipher;
        this.propertyKey = StringUtils.hasText(propertyKey) ? propertyKey.trim() : null;
    }

    /**
     * Where the key comes from. A stored key wins even if it cannot be decrypted (e.g. after the encryption key changed):
     * the sign in then fails instead of silently switching to local passwords.
     */
    public Source source() {
        if (storedValue().isPresent()) {
            return Source.DATABASE;
        }
        return propertyKey != null ? Source.PROPERTIES : Source.NONE;
    }

    /** Whether the members sign in through Vereinsflieger. */
    public boolean isEnabled() {
        return source() != Source.NONE;
    }

    /** Whether a stored key exists that cannot be decrypted with the configured encryption key. */
    public boolean isUnreadable() {
        return storedValue().map(value -> {
            try {
                cipher.decrypt(value, SettingConstants.VF_API_KEY);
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
                return Optional.of(cipher.decrypt(stored.get(), SettingConstants.VF_API_KEY));
            } catch (IllegalStateException e) {
                log.error("The stored Vereinsflieger API key cannot be decrypted: {}", e.getMessage());
                throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "The Vereinsflieger API key cannot be read");
            }
        }
        return Optional.ofNullable(propertyKey);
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
        setting.setSettingValue(cipher.encrypt(apiKey, SettingConstants.VF_API_KEY));
        commonSettingsRepository.save(setting);
    }

    /** Removes the stored key; the configuration is the fallback again. */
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
