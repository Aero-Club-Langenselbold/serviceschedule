package de.ct.manager.schedule.util;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Web addresses typed in by somebody, which the UI links. */
public final class WebAddress {

    private WebAddress() {
    }

    /** As http(s) URL ("www.example.com" gets https://), so it can be linked safely; blank is {@code null}, anything else {@code 400}. */
    public static String check(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String website = value.strip();
        if (!website.matches("(?i)^https?://.*")) {
            website = "https://" + website;
        }
        if (!website.matches("(?i)^https?://[^\\s/?#]+\\.[^\\s/?#]+(?:[/?#]\\S*)?$")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid website");
        }
        return website;
    }
}
