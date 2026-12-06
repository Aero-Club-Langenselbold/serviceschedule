package de.ct.manager.schedule.winch;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;

/** The syntax of the logbook texts: placeholders, plural forms, optional parts and what is refused. */
class LogbookTemplateUnitTest {

    private static final Set<String> ALLOWED = Set.of("rope", "launches", "driver", "comment");
    private static final Set<String> NUMBERS = Set.of("launches");

    private static String render(String template, Object... pairs) {
        Map<String, Object> values = new HashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            values.put((String) pairs[i], pairs[i + 1]);
        }
        return LogbookTemplate.parse(template, ALLOWED, NUMBERS).render(values);
    }

    private static void refused(String template, String reason) {
        Assertions.assertThatThrownBy(() -> LogbookTemplate.parse(template, ALLOWED, NUMBERS))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining(reason);
    }

    @Test
    void testPlaceholdersAndPluralForms() {
        Assertions.assertThat(render("{rope} – {launches} {launches|Start|Starts}", "rope", "Seil 1", "launches", 1)).isEqualTo("Seil 1 – 1 Start");
        Assertions.assertThat(render("{rope} – {launches} {launches|Start|Starts}", "rope", "Seil 1", "launches", 2)).isEqualTo("Seil 1 – 2 Starts");
        Assertions.assertThat(render("{launches} {launches|Start|Starts}", "launches", 0)).isEqualTo("0 Starts");
        // an empty plural word is allowed, spaces around the name are ignored
        Assertions.assertThat(render("{ launches } Start{launches||s}", "launches", 3)).isEqualTo("3 Starts");
        // empty values print nothing
        Assertions.assertThat(render("{rope}: {comment}", "rope", "Seil 1")).isEqualTo("Seil 1: ");
    }

    @Test
    void testOptionalPartsAreLeftOutWhenAPlaceholderInThemIsEmptyOrZero() {
        String template = "{rope}[ – {launches} {launches|Start|Starts}][ ({driver})][: {comment}]";
        Assertions.assertThat(render(template, "rope", "Seil 1", "launches", 2, "driver", "Uta", "comment", "ok")).isEqualTo("Seil 1 – 2 Starts (Uta): ok");
        Assertions.assertThat(render(template, "rope", "Seil 1", "launches", 0, "driver", null, "comment", " ")).isEqualTo("Seil 1");
        Assertions.assertThat(render("[Rope {rope}]", "rope", "")).isEmpty();
        // text only: always there
        Assertions.assertThat(render("{rope}[ !]", "rope", "Seil 1")).isEqualTo("Seil 1 !");
    }

    @Test
    void testValuesListsThePlaceholdersUsedAsValue() {
        Assertions.assertThat(LogbookTemplate.parse("{rope}[ {launches|a|b}]", ALLOWED, NUMBERS).values()).containsExactly("rope");
    }

    @Test
    void testInvalidTemplatesAreRefused() {
        refused("{rope} {unknown}", "unknown placeholder {unknown}");
        refused("{rope", "unclosed {");
        refused("{rope[}]", "unclosed {");
        refused("rope}", "unexpected }");
        refused("[{rope}", "unclosed [");
        refused("{rope}]", "unexpected ]");
        refused("[[{rope}]]", "nested [");
        refused("{rope|a|b}", "plural form only for numbers");
        refused("{launches|Start}", "needs two words");
        refused("{launches|a|b|c}", "needs two words");
    }

    @Test
    void testEveryTextChecksItsRequiredPlaceholders() {
        Assertions.assertThatThrownBy(() -> WinchLogbookText.TRAINING.parse("• {student}[ – {launches|Schlepp|Schlepps}]"))
                .hasMessage("missing {launches}");
        Assertions.assertThatThrownBy(() -> WinchLogbookText.ANSWER.parse("Frage")).hasMessage("missing {question}, {answer}");
        Assertions.assertThatThrownBy(() -> WinchLogbookText.ANSWER_YES.parse("  ")).hasMessage("empty");
        Assertions.assertThatThrownBy(() -> WinchLogbookText.ROPE.parse("{rope}\n")).hasMessage("line break");
        // a placeholder of another text is unknown here
        Assertions.assertThatThrownBy(() -> WinchLogbookText.PHOTOS.parse("{photos} {rope}")).hasMessage("unknown placeholder {rope}");
        Assertions.assertThat(WinchLogbookText.TRAINING.parse("{student}: {launches}").values()).containsExactlyInAnyOrder("student", "launches");
        Assertions.assertThat(WinchLogbookText.ANSWER_YES.parse("Yes").values()).isEmpty();
        Assertions.assertThat(WinchLogbookText.INCIDENT.numbers()).isEmpty();
        Assertions.assertThat(WinchLogbookText.ROPE.numbers()).containsExactly("launches");
    }
}
