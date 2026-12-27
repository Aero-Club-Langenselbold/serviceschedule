package de.ct.manager.schedule.plugins.whatsapp;

import java.util.Optional;

/** Mobile numbers are stored as somebody typed them; WhatsApp wants them international and with digits only. */
final class WhatsAppNumber {

    /** Numbers without country code are German ones, like the clubs. */
    private static final String COUNTRY_CODE = "49";

    private WhatsAppNumber() {
    }

    /** "0173 1234567", "+49 (0)173 1234567" and "0049 173/1234567" → {@code 491731234567}; empty for anything that is no such number. */
    static Optional<String> international(String number) {
        if (number == null) {
            return Optional.empty();
        }
        // "(0)" is only dialled within the country
        boolean withCountryCode = number.strip().startsWith("+") || number.strip().startsWith("00");
        String digits = (withCountryCode ? number.replaceFirst("\\(\\s*0\\s*\\)", "") : number).replaceAll("[\\s()+./\\-\u2013]", "");
        if (!digits.matches("[0-9]+")) {
            return Optional.empty();
        }
        if (digits.startsWith("00")) {
            digits = digits.substring(2);
        } else if (!withCountryCode) {
            if (!digits.startsWith("0")) {
                // neither a national nor an international number
                return Optional.empty();
            }
            digits = COUNTRY_CODE + digits.substring(1);
        }
        // E.164: 15 digits at most
        return digits.matches("[1-9][0-9]{7,14}") ? Optional.of(digits) : Optional.empty();
    }
}
