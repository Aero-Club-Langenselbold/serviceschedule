package de.ct.manager.schedule.plugins.whatsapp;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Address and API key of the WhatsApp gateway, and the address members open the application with ({@code appUrl}, for the
 * links in the messages). Always all of them: with the address alone somebody could have the stored key
 * sent to an address of their own.
 */
public record WhatsAppRequest(
        @NotBlank @Size(max = 255) String url,
        @NotBlank @Size(max = 200) String appUrl,
        // goes into a header
        @NotBlank @Size(max = 100) @Pattern(regexp = "\\s*[\\x21-\\x7E]+\\s*", message = "must not contain spaces or special characters") String apiKey) {

    @Override
    public String toString() {
        // never log the key
        return "WhatsAppRequest[url=" + url + ", appUrl=" + appUrl + "]";
    }
}
