package de.ct.manager.schedule.tenant;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;

/** The first club is one like any other: nothing but the migrations that created it and their rollback knows its id. */
class NoFixedTenantUnitTest {

    @Test
    void testTheIdOfTheFirstClubIsOnlyInItsMigrations() throws IOException {
        try (Stream<Path> files = Files.walk(Path.of("src/main"))) {
            List<String> found = files.filter(Files::isRegularFile).filter(NoFixedTenantUnitTest::namesTheClub)
                    .map(file -> file.getFileName().toString()).filter(name -> !name.matches("(V4\\.[0-3]|U4\\.\\d+)__.*\\.sql")).toList();
            Assertions.assertThat(found).isEmpty();
        }
    }

    private static boolean namesTheClub(Path file) {
        try {
            String content = new String(Files.readAllBytes(file), java.nio.charset.StandardCharsets.ISO_8859_1);
            return content.contains(TestTenant.ID) || content.contains("LANGENSELBOLD");
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    @Test
    void testWithoutAClubThereIsAnErrorInsteadOfADefault() {
        CurrentTenant currentTenant = new CurrentTenant();
        Assertions.assertThat(currentTenant.id()).isEqualTo(TestTenant.ID);
        try (var none = TenantContext.enter(null)) {
            Assertions.assertThatIllegalStateException().isThrownBy(currentTenant::id);
            Assertions.assertThat(currentTenant.idOrNone()).isEmpty();
            try (var club = TenantContext.enter("other")) {
                Assertions.assertThat(currentTenant.id()).isEqualTo("other");
            }
            Assertions.assertThat(TenantContext.current()).isNull();
        }
        Assertions.assertThat(TenantContext.current()).isEqualTo(TestTenant.ID);
    }
}
