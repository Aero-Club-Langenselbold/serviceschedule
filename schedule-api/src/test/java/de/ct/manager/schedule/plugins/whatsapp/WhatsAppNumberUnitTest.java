package de.ct.manager.schedule.plugins.whatsapp;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

class WhatsAppNumberUnitTest {

    @Test
    void testNumbersBecomeInternational() {
        for (String number : List.of("0173 1234567", "0173/123-4567", "(0173) 1234567", "+49 173 1234567", "+49 (0)173 1234567", "0049 173 1234567", "0049(0)173.1234567")) {
            assertThat(WhatsAppNumber.international(number)).as(number).contains("491731234567");
        }
        assertThat(WhatsAppNumber.international("+43 664 1234567")).contains("436641234567");
    }

    @Test
    void testAnythingElseIsNoNumber() {
        for (String number : List.of("", " ", "173 1234567", "0173", "keine", "0173 1234567 (Eva)", "+49 173 1234567 oder 0170 7654321", "0000 1234567")) {
            assertThat(WhatsAppNumber.international(number)).as(number).isEmpty();
        }
        assertThat(WhatsAppNumber.international(null)).isEmpty();
    }
}
