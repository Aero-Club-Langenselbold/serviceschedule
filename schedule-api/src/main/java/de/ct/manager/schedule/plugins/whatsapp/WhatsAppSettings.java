package de.ct.manager.schedule.plugins.whatsapp;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Optional;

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
 * Address and API key of the WhatsApp gateway of the current club, in the common settings. The key is stored encrypted
 * like the one of Vereinsflieger ({@code VFApiKeyStore}) and never leaves the backend except to the gateway.
 */
@Component
@Slf4j
public class WhatsAppSettings {

    /** Where to send messages, the key to do so and the address of the application (without slash at the end) for the links. */
    public record Gateway(URI url, String apiKey, String appUrl) {

        @Override
        public String toString() {
            return "Gateway[url=" + url + "]";
        }
    }

    private final CommonSettingsRepository repository;
    private final SecretCipher cipher;
    private final CurrentTenant currentTenant;

    public WhatsAppSettings(CommonSettingsRepository repository, SecretCipher cipher, CurrentTenant currentTenant) {
        this.repository = repository;
        this.cipher = cipher;
        this.currentTenant = currentTenant;
    }

    /** The gateway if address and key are set and the key can be read. */
    public Optional<Gateway> gateway() {
        Optional<String> url = value(SettingConstants.WHATSAPP_URL);
        Optional<String> key = value(SettingConstants.WHATSAPP_API_KEY);
        if (url.isEmpty() || key.isEmpty()) {
            return Optional.empty();
        }
        try {
            return Optional.of(new Gateway(URI.create(url.get()), decrypt(key.get()), value(SettingConstants.WHATSAPP_APP_URL).orElse(null)));
        } catch (IllegalStateException e) {
            log.error("The stored WhatsApp API key cannot be decrypted: {}", e.getMessage());
            return Optional.empty();
        }
    }

    public WhatsAppStatus status() {
        Optional<String> key = value(SettingConstants.WHATSAPP_API_KEY);
        return new WhatsAppStatus(value(SettingConstants.WHATSAPP_URL).orElse(null), value(SettingConstants.WHATSAPP_APP_URL).orElse(null), key.isPresent(), cipher.isAvailable(), key.filter(this::isUnreadable).isPresent());
    }

    /** {@code 409} without encryption key, {@code 400} for anything but an http(s) address. */
    @Transactional
    public void store(String url, String appUrl, String apiKey) {
        if (!cipher.isAvailable()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "No encryption key configured, the API key cannot be stored");
        }
        saveSetting(SettingConstants.WHATSAPP_URL, checkUrl(url));
        saveSetting(SettingConstants.WHATSAPP_APP_URL, checkUrl(appUrl).replaceFirst("/+$", ""));
        saveSetting(SettingConstants.WHATSAPP_API_KEY, cipher.encryptForTenant(apiKey.trim(), currentTenant.id(), SettingConstants.WHATSAPP_API_KEY));
    }

    @Transactional
    public void remove() {
        for (String key : new String[] { SettingConstants.WHATSAPP_URL, SettingConstants.WHATSAPP_APP_URL, SettingConstants.WHATSAPP_API_KEY }) {
            repository.findSettingByKey(key).ifPresent(repository::delete);
        }
    }

    /** The gateway usually runs next to the application, so unlike {@code WebAddress} also "localhost" or the name of a container. */
    private static String checkUrl(String url) {
        try {
            URI uri = new URI(url.trim());
            if (uri.getHost() != null && uri.getUserInfo() == null && ("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme()))) {
                return uri.toString();
            }
        } catch (URISyntaxException e) {
            // answered below
        }
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid address");
    }

    private void saveSetting(String key, String value) {
        CommonSettings setting = repository.findSettingByKey(key).orElseGet(() -> new CommonSettings(key, null));
        setting.setSettingValue(value);
        repository.save(setting);
    }

    private String decrypt(String stored) {
        return cipher.decryptForTenant(stored, currentTenant.id(), SettingConstants.WHATSAPP_API_KEY);
    }

    private boolean isUnreadable(String stored) {
        try {
            decrypt(stored);
            return false;
        } catch (IllegalStateException e) {
            return true;
        }
    }

    private Optional<String> value(String key) {
        return repository.findSettingByKey(key).map(CommonSettings::getSettingValue).filter(StringUtils::hasText);
    }
}
