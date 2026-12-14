package de.ct.manager.schedule.util;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * Encrypts secrets the application has to read again (e.g. the Vereinsflieger API key) before they are stored in the
 * database, so a dump or backup of the database alone does not reveal them. AES-256-GCM with a random IV per value;
 * the key comes from {@code app.settingsEncryptionKey} (Base64, 32 bytes) and never from the database. Without the
 * property nothing can be encrypted ({@link #isAvailable()}).
 * <p>
 * Stored format: {@code v1:} + Base64(IV || ciphertext with tag). The context (e.g. the setting key) is bound as
 * associated data, so a value cannot be copied to another setting. Secrets of a club ({@code v2:}) are bound to the club
 * as well, so they cannot be copied to another one; {@code v1:} is for the secrets of an account.
 */
@Component
public class SecretCipher {

    private static final String PREFIX = "v1:";
    private static final String TENANT_PREFIX = "v2:";
    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    private static final int IV_LENGTH = 12;
    private static final int TAG_BITS = 128;
    private static final int KEY_LENGTH = 32;

    private final SecretKey key;
    private final SecureRandom random = new SecureRandom();

    public SecretCipher(@Value("${app.settingsEncryptionKey:}") String base64Key) {
        if (!StringUtils.hasText(base64Key)) {
            this.key = null;
            return;
        }
        byte[] bytes;
        try {
            bytes = Base64.getDecoder().decode(base64Key.trim());
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("app.settingsEncryptionKey is not valid Base64");
        }
        if (bytes.length != KEY_LENGTH) {
            throw new IllegalStateException("app.settingsEncryptionKey must be " + KEY_LENGTH + " bytes (Base64 encoded), got " + bytes.length);
        }
        this.key = new SecretKeySpec(bytes, "AES");
    }

    /** Whether an encryption key is configured. */
    public boolean isAvailable() {
        return key != null;
    }

    public String encrypt(String plainText, String context) {
        return encrypt(PREFIX, plainText, context);
    }

    /** Encrypts a secret of a club, only {@link #decryptForTenant} with the same club and context reads it. */
    public String encryptForTenant(String plainText, String tenantId, String context) {
        return encrypt(TENANT_PREFIX, plainText, tenantContext(tenantId, context));
    }

    /** Whether the value is bound to a club, so written by {@link #encryptForTenant}. */
    public static boolean isBoundToTenant(String stored) {
        return stored != null && stored.startsWith(TENANT_PREFIX);
    }

    private static String tenantContext(String tenantId, String context) {
        return tenantId + ":" + context;
    }

    private String encrypt(String prefix, String plainText, String context) {
        requireKey();
        try {
            byte[] iv = new byte[IV_LENGTH];
            random.nextBytes(iv);
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
            cipher.updateAAD(context.getBytes(StandardCharsets.UTF_8));
            byte[] encrypted = cipher.doFinal(plainText.getBytes(StandardCharsets.UTF_8));
            byte[] stored = ByteBuffer.allocate(iv.length + encrypted.length).put(iv).put(encrypted).array();
            return prefix + Base64.getEncoder().encodeToString(stored);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Encrypting the secret failed", e);
        }
    }

    /**
     * Decrypts a value of {@link #encrypt}. Throws {@link IllegalStateException} without the key, for a value of another
     * key or context and for a damaged value; the message never contains the value.
     */
    public String decrypt(String stored, String context) {
        return decrypt(PREFIX, stored, context);
    }

    /** Decrypts a value of {@link #encryptForTenant}, fails like {@link #decrypt}, also for a value of another club. */
    public String decryptForTenant(String stored, String tenantId, String context) {
        return decrypt(TENANT_PREFIX, stored, tenantContext(tenantId, context));
    }

    private String decrypt(String prefix, String stored, String context) {
        requireKey();
        if (stored == null || !stored.startsWith(prefix)) {
            throw new IllegalStateException("The stored secret is not encrypted in a known format");
        }
        try {
            byte[] bytes = Base64.getDecoder().decode(stored.substring(prefix.length()));
            if (bytes.length <= IV_LENGTH) {
                throw new IllegalStateException("The stored secret is too short");
            }
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, bytes, 0, IV_LENGTH));
            cipher.updateAAD(context.getBytes(StandardCharsets.UTF_8));
            byte[] plain = cipher.doFinal(bytes, IV_LENGTH, bytes.length - IV_LENGTH);
            return new String(plain, StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            throw new IllegalStateException("The stored secret cannot be decrypted (other key or damaged value)");
        }
    }

    private void requireKey() {
        if (key == null) {
            throw new IllegalStateException("No encryption key configured (app.settingsEncryptionKey)");
        }
    }
}
