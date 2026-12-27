package de.ct.manager.schedule.plugins.whatsapp;

/**
 * What administrators learn about the WhatsApp gateway: its address, the one of the application for the links, whether a key is stored, whether one can be stored
 * (an encryption key is configured) and whether the stored one cannot be decrypted. Never the key itself.
 */
public record WhatsAppStatus(String url, String appUrl, boolean keySet, boolean encryptionAvailable, boolean unreadable) {
}
