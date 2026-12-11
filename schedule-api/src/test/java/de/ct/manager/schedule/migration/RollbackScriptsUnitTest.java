package de.ct.manager.schedule.migration;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;

/** Until the tenancy work is finished, every migration after the reference point comes with its rollback script. */
class RollbackScriptsUnitTest {

    @Test
    void testEveryMigrationAfterTheReferenceHasARollbackScript() throws Exception {
        Assertions.assertThat(RollbackScripts.rollbacks())
                .extracting(script -> "U" + script.version() + "__" + script.name())
                .containsExactlyElementsOf(RollbackScripts.migrationsAfterReference().stream()
                        .map(script -> "U" + script.version() + "__" + script.name())
                        .toList());
    }

    @Test
    void testEveryRollbackScriptRemovesItsVersionFromTheHistory() throws Exception {
        for (RollbackScripts.Script script : RollbackScripts.rollbacks()) {
            Assertions.assertThat(script.resource().getContentAsString(java.nio.charset.StandardCharsets.UTF_8))
                    .as(script.resource().getFilename())
                    .contains("DELETE FROM flyway_schema_history WHERE version = '" + script.version() + "';");
        }
    }
}
