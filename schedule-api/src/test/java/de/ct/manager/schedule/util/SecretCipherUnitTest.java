package de.ct.manager.schedule.util;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Base64;

import org.junit.jupiter.api.Test;

class SecretCipherUnitTest {

    private static final String KEY = Base64.getEncoder().encodeToString("0123456789abcdef0123456789abcdef".getBytes());
    private static final String OTHER_KEY = Base64.getEncoder().encodeToString("fedcba9876543210fedcba9876543210".getBytes());

    private final SecretCipher cipher = new SecretCipher(KEY);

    @Test
    void testEncryptsAndDecrypts() {
        String stored = cipher.encrypt("geheimer-key", "vf_api_key");

        assertThat(stored).startsWith("v1:").doesNotContain("geheimer-key");
        assertThat(cipher.decrypt(stored, "vf_api_key")).isEqualTo("geheimer-key");
    }

    @Test
    void testUsesAFreshIvForEveryValue() {
        assertThat(cipher.encrypt("geheimer-key", "vf_api_key")).isNotEqualTo(cipher.encrypt("geheimer-key", "vf_api_key"));
    }

    @Test
    void testRefusesOtherKeysOtherContextsAndDamagedValues() {
        String stored = cipher.encrypt("geheimer-key", "vf_api_key");

        assertThatThrownBy(() -> new SecretCipher(OTHER_KEY).decrypt(stored, "vf_api_key")).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> cipher.decrypt(stored, "alarm_password")).isInstanceOf(IllegalStateException.class);

        char last = stored.charAt(stored.length() - 2);
        String damaged = stored.substring(0, stored.length() - 2) + (last == 'A' ? 'B' : 'A') + stored.charAt(stored.length() - 1);
        assertThatThrownBy(() -> cipher.decrypt(damaged, "vf_api_key")).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> cipher.decrypt("geheimer-key", "vf_api_key")).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> cipher.decrypt("v1:###", "vf_api_key")).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> cipher.decrypt("v1:AAAA", "vf_api_key")).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void testSecretsOfAClubAreOnlyReadForThisClub() {
        String stored = cipher.encryptForTenant("geheimer-key", "club-a", "vf_api_key");

        assertThat(stored).startsWith("v2:");
        assertThat(SecretCipher.isBoundToTenant(stored)).isTrue();
        assertThat(cipher.decryptForTenant(stored, "club-a", "vf_api_key")).isEqualTo("geheimer-key");
        assertThatThrownBy(() -> cipher.decryptForTenant(stored, "club-b", "vf_api_key")).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> cipher.decryptForTenant(stored, "club-a", "alarm_password")).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> cipher.decrypt(stored, "vf_api_key")).isInstanceOf(IllegalStateException.class);
        // relabelled as the other format it stays unreadable
        assertThatThrownBy(() -> cipher.decrypt("v1:" + stored.substring(3), "vf_api_key")).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void testErrorsNeverContainTheValue() {
        assertThatThrownBy(() -> cipher.decrypt("geheimer-key", "vf_api_key")).message().doesNotContain("geheimer-key");
    }

    @Test
    void testIsUnavailableWithoutKey() {
        SecretCipher none = new SecretCipher("");

        assertThat(none.isAvailable()).isFalse();
        assertThat(cipher.isAvailable()).isTrue();
        assertThatThrownBy(() -> none.encrypt("x", "vf_api_key")).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void testRejectsInvalidKeysAtStartup() {
        assertThatThrownBy(() -> new SecretCipher("not base64 !")).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new SecretCipher(Base64.getEncoder().encodeToString(new byte[16]))).isInstanceOf(IllegalStateException.class);
    }
}
