package de.ct.manager.schedule.adminaccess;

import java.nio.charset.StandardCharsets;
import java.time.Instant;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class TotpUnitTest {

    // the key of the test vectors of RFC 6238 (SHA-1)
    private static final String SECRET = Totp.encodeBase32("12345678901234567890".getBytes(StandardCharsets.US_ASCII));

    /** RFC 6238, appendix B, the last 6 of the 8 digits. */
    @ParameterizedTest
    @CsvSource({ "59,287082", "1111111109,081804", "1111111111,050471", "1234567890,005924", "2000000000,279037", "20000000000,353130" })
    void testVectorsOfTheRfc(long time, String code) {
        Assertions.assertThat(Totp.codeAt(SECRET, Instant.ofEpochSecond(time))).isEqualTo(code);
        Assertions.assertThat(Totp.matchingStep(SECRET, code, Instant.ofEpochSecond(time))).hasValue(time / 30);
    }

    @Test
    void testAcceptsOneStepAroundNowOnly() {
        Instant now = Instant.ofEpochSecond(1_800_000_000);
        long step = now.getEpochSecond() / 30;
        Assertions.assertThat(Totp.matchingStep(SECRET, Totp.codeAt(SECRET, now.minusSeconds(30)), now)).hasValue(step - 1);
        Assertions.assertThat(Totp.matchingStep(SECRET, Totp.codeAt(SECRET, now.plusSeconds(30)), now)).hasValue(step + 1);
        Assertions.assertThat(Totp.matchingStep(SECRET, Totp.codeAt(SECRET, now.minusSeconds(60)), now)).isEmpty();
        Assertions.assertThat(Totp.matchingStep(SECRET, Totp.codeAt(SECRET, now.plusSeconds(60)), now)).isEmpty();
    }

    @Test
    void testRefusesAnythingButSixDigits() {
        Instant now = Instant.ofEpochSecond(59);
        for (String code : new String[] { null, "", "28708", "2870820", "28708a", "٢٨٧٠٨٢" }) {
            Assertions.assertThat(Totp.matchingStep(SECRET, code, now)).isEmpty();
        }
    }

    @Test
    void testSecretsAndUri() {
        Assertions.assertThat(SECRET).isEqualTo("GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ");
        Assertions.assertThat(new String(Totp.decodeBase32(SECRET), StandardCharsets.US_ASCII)).isEqualTo("12345678901234567890");
        Assertions.assertThat(Totp.newSecret()).matches("[A-Z2-7]{32}").isNotEqualTo(Totp.newSecret());
        Assertions.assertThat(Totp.uri("Aero Club", "a+b@club.de", "ABC"))
                .isEqualTo("otpauth://totp/Aero%20Club:a%2Bb%40club.de?secret=ABC&issuer=Aero%20Club");
    }
}
