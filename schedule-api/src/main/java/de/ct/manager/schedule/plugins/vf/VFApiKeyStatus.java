package de.ct.manager.schedule.plugins.vf;

/**
 * What administrators learn about the Vereinsflieger sign in: where the API key comes from, whether one can be stored
 * (an encryption key is configured), whether a stored key cannot be decrypted, and the security question with its
 * answer (the members have to be told it). Never the key itself.
 */
public record VFApiKeyStatus(VFApiKeyStore.Source source, boolean encryptionAvailable, boolean unreadable,
        String securityQuestion, String securityAnswer) {

    @Override
    public String toString() {
        return "VFApiKeyStatus[source=" + source + ", encryptionAvailable=" + encryptionAvailable + ", unreadable=" + unreadable + "]";
    }
}
