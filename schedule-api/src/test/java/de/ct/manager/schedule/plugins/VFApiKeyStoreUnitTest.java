package de.ct.manager.schedule.plugins;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Base64;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import de.ct.manager.schedule.plugins.vf.VFApiKeyStore;
import de.ct.manager.schedule.plugins.vf.VFApiKeyStore.Source;
import de.ct.manager.schedule.settings.CommonSettings;
import de.ct.manager.schedule.settings.CommonSettingsRepository;
import de.ct.manager.schedule.settings.SettingConstants;
import de.ct.manager.schedule.tenant.CurrentTenant;
import de.ct.manager.schedule.util.SecretCipher;

class VFApiKeyStoreUnitTest {

    private static final SecretCipher CIPHER = new SecretCipher(Base64.getEncoder().encodeToString("0123456789abcdef0123456789abcdef".getBytes()));
    private static final SecretCipher OTHER_CIPHER = new SecretCipher(Base64.getEncoder().encodeToString("fedcba9876543210fedcba9876543210".getBytes()));

    private final CommonSettingsRepository repository = mock(CommonSettingsRepository.class);

    private VFApiKeyStore store(SecretCipher cipher) {
        return new VFApiKeyStore(repository, cipher, new CurrentTenant());
    }

    private void stored(String value) {
        when(repository.findSettingByKey(SettingConstants.VF_API_KEY)).thenReturn(Optional.of(new CommonSettings(SettingConstants.VF_API_KEY, value)));
    }

    @Test
    void testWithoutAStoredKeyMembersSignInLocally() {
        // there is no fallback in the configuration any more
        when(repository.findSettingByKey(SettingConstants.VF_API_KEY)).thenReturn(Optional.empty());
        VFApiKeyStore store = store(CIPHER);
        assertThat(store.source()).isEqualTo(Source.NONE);
        assertThat(store.isEnabled()).isFalse();
        assertThat(store.currentKey()).isEmpty();
    }

    @Test
    void testUsesTheStoredKey() {
        stored(CIPHER.encryptForTenant("stored-key", CurrentTenant.LANGENSELBOLD, SettingConstants.VF_API_KEY));
        VFApiKeyStore store = store(CIPHER);

        assertThat(store.source()).isEqualTo(Source.DATABASE);
        assertThat(store.isEnabled()).isTrue();
        assertThat(store.currentKey()).contains("stored-key");
        assertThat(store.isUnreadable()).isFalse();
    }

    @Test
    void testABlankStoredValueCountsAsNotSet() {
        stored("");
        VFApiKeyStore store = store(CIPHER);
        assertThat(store.source()).isEqualTo(Source.NONE);
        assertThat(store.currentKey()).isEmpty();
    }

    @Test
    void testAnUnreadableStoredKeyKeepsVereinsfliegerOnButFailsTheSignIn() {
        // e.g. the encryption key was changed: no silent switch to local passwords
        stored(OTHER_CIPHER.encryptForTenant("stored-key", CurrentTenant.LANGENSELBOLD, SettingConstants.VF_API_KEY));
        VFApiKeyStore store = store(CIPHER);

        assertThat(store.source()).isEqualTo(Source.DATABASE);
        assertThat(store.isEnabled()).isTrue();
        assertThat(store.isUnreadable()).isTrue();
        assertThatThrownBy(store::currentKey).isInstanceOfSatisfying(ResponseStatusException.class,
                e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));
    }

    @Test
    void testStoresTheKeyEncrypted() {
        when(repository.findSettingByKey(SettingConstants.VF_API_KEY)).thenReturn(Optional.empty());

        store(CIPHER).store("new-key");

        ArgumentCaptor<CommonSettings> saved = ArgumentCaptor.forClass(CommonSettings.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().getSettingKey()).isEqualTo(SettingConstants.VF_API_KEY);
        assertThat(saved.getValue().getSettingValue()).doesNotContain("new-key");
        assertThat(CIPHER.decryptForTenant(saved.getValue().getSettingValue(), CurrentTenant.LANGENSELBOLD, SettingConstants.VF_API_KEY)).isEqualTo("new-key");
        // for the rollback
        assertThat(CIPHER.decrypt(saved.getValue().getLegacyValue(), SettingConstants.VF_API_KEY)).isEqualTo("new-key");
    }

    @Test
    void testAKeyOfAnotherClubIsUnreadable() {
        stored(CIPHER.encryptForTenant("stored-key", "other-club", SettingConstants.VF_API_KEY));

        assertThat(store(CIPHER).isUnreadable()).isTrue();
    }

    @Test
    void testAKeyFromBeforeTheClubsIsBoundToTheClubAtTheStart() {
        CommonSettings setting = new CommonSettings(SettingConstants.VF_API_KEY, CIPHER.encrypt("stored-key", SettingConstants.VF_API_KEY));
        when(repository.findSettingByKey(SettingConstants.VF_API_KEY)).thenReturn(Optional.of(setting));
        VFApiKeyStore store = store(CIPHER);
        assertThat(store.currentKey()).contains("stored-key");

        store.bindToClub();

        verify(repository).save(setting);
        assertThat(setting.getSettingValue()).startsWith("v2:");
        assertThat(CIPHER.decrypt(setting.getLegacyValue(), SettingConstants.VF_API_KEY)).isEqualTo("stored-key");
        assertThat(store.currentKey()).contains("stored-key");
        // once
        String bound = setting.getSettingValue();
        store.bindToClub();
        assertThat(setting.getSettingValue()).isEqualTo(bound);
    }

    @Test
    void testAnUnreadableKeyFromBeforeTheClubsStaysAsItIs() {
        String former = OTHER_CIPHER.encrypt("stored-key", SettingConstants.VF_API_KEY);
        CommonSettings setting = new CommonSettings(SettingConstants.VF_API_KEY, former);
        when(repository.findSettingByKey(SettingConstants.VF_API_KEY)).thenReturn(Optional.of(setting));

        store(CIPHER).bindToClub();

        verify(repository, never()).save(any());
        assertThat(setting.getSettingValue()).isEqualTo(former);
    }

    @Test
    void testCannotStoreWithoutEncryptionKey() {
        VFApiKeyStore store = store(new SecretCipher(""));

        assertThat(store.canStore()).isFalse();
        assertThatThrownBy(() -> store.store("new-key")).isInstanceOfSatisfying(ResponseStatusException.class,
                e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.CONFLICT));
        verify(repository, never()).save(any());
    }

    @Test
    void testTheSecurityQuestionNeedsQuestionAndAnswer() {
        VFApiKeyStore store = store(CIPHER);
        assertThat(store.hasSecurityQuestion()).isFalse();

        when(repository.findSettingByKey(SettingConstants.SECURITY_QUESTION)).thenReturn(Optional.of(new CommonSettings(SettingConstants.SECURITY_QUESTION, " Lieblingsfarbe? ")));
        when(repository.findSettingByKey(SettingConstants.SECURITY_ANSWER)).thenReturn(Optional.of(new CommonSettings(SettingConstants.SECURITY_ANSWER, "  ")));
        assertThat(store.securityQuestion()).contains("Lieblingsfarbe?");
        assertThat(store.securityAnswer()).isEmpty();
        assertThat(store.hasSecurityQuestion()).isFalse();

        when(repository.findSettingByKey(SettingConstants.SECURITY_ANSWER)).thenReturn(Optional.of(new CommonSettings(SettingConstants.SECURITY_ANSWER, "Blau")));
        assertThat(store.hasSecurityQuestion()).isTrue();
    }
}
