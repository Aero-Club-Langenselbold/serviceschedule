package de.ct.manager.schedule.winch;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * A one line text template with placeholders, as winch book administrators write them for the logbook:
 * <ul>
 * <li>{@code {name}} – the value; empty values print nothing.</li>
 * <li>{@code {name|one|many}} – only for numbers: "one" for 1, else "many", e.g. {@code {launches} {launches|Start|Starts}}.</li>
 * <li>{@code [ … ]} – optional part: left out when a placeholder in it is empty or 0, e.g. {@code [ ({driver})]}. Not
 * nested.</li>
 * </ul>
 * Braces and brackets have no other meaning, so they cannot appear as text.
 */
public final class LogbookTemplate {

    private sealed interface Part permits Text, Value, Plural, Section {
    }

    private record Text(String text) implements Part {
    }

    private record Value(String name) implements Part {
    }

    private record Plural(String name, String one, String many) implements Part {
    }

    private record Section(List<Part> parts) implements Part {
    }

    private final List<Part> parts;
    private final Set<String> values;

    private LogbookTemplate(List<Part> parts, Set<String> values) {
        this.parts = parts;
        this.values = values;
    }

    /** The placeholders used as value ({@code {name}}), plural forms not counted. */
    public Set<String> values() {
        return values;
    }

    /**
     * Parses a template; allowed: the placeholders that may appear, numbers: those of them that hold numbers.
     * IllegalArgumentException with the reason if the template is not valid.
     */
    public static LogbookTemplate parse(String template, Set<String> allowed, Set<String> numbers) {
        List<Part> top = new ArrayList<>();
        List<Part> optional = null;
        Set<String> values = new LinkedHashSet<>();
        StringBuilder text = new StringBuilder();
        int i = 0;
        while (i < template.length()) {
            char c = template.charAt(i);
            if (c == '{') {
                int end = template.indexOf('}', i);
                if (end < 0) {
                    throw new IllegalArgumentException("unclosed {");
                }
                String inner = template.substring(i + 1, end);
                if (inner.contains("{") || inner.contains("[") || inner.contains("]")) {
                    throw new IllegalArgumentException("unclosed {");
                }
                flush(text, optional != null ? optional : top);
                Part part = placeholder(inner, allowed, numbers);
                if (part instanceof Value value) {
                    values.add(value.name());
                }
                (optional != null ? optional : top).add(part);
                i = end + 1;
                continue;
            }
            if (c == '}') {
                throw new IllegalArgumentException("unexpected }");
            }
            if (c == '[') {
                if (optional != null) {
                    throw new IllegalArgumentException("nested [");
                }
                flush(text, top);
                optional = new ArrayList<>();
            } else if (c == ']') {
                if (optional == null) {
                    throw new IllegalArgumentException("unexpected ]");
                }
                flush(text, optional);
                top.add(new Section(List.copyOf(optional)));
                optional = null;
            } else {
                text.append(c);
            }
            i++;
        }
        if (optional != null) {
            throw new IllegalArgumentException("unclosed [");
        }
        flush(text, top);
        return new LogbookTemplate(List.copyOf(top), Set.copyOf(values));
    }

    private static Part placeholder(String inner, Set<String> allowed, Set<String> numbers) {
        String[] pieces = inner.split("\\|", -1);
        String name = pieces[0].trim();
        if (!allowed.contains(name)) {
            throw new IllegalArgumentException("unknown placeholder {" + name + "}");
        }
        if (pieces.length == 1) {
            return new Value(name);
        }
        if (pieces.length != 3) {
            throw new IllegalArgumentException("plural form {" + name + "|one|many} needs two words");
        }
        if (!numbers.contains(name)) {
            throw new IllegalArgumentException("plural form only for numbers, not {" + name + "}");
        }
        return new Plural(name, pieces[1], pieces[2]);
    }

    private static void flush(StringBuilder text, List<Part> into) {
        if (!text.isEmpty()) {
            into.add(new Text(text.toString()));
            text.setLength(0);
        }
    }

    /** The text with the values (strings or numbers; missing = empty). */
    public String render(Map<String, ?> values) {
        StringBuilder out = new StringBuilder();
        for (Part part : parts) {
            if (part instanceof Section optional) {
                if (optional.parts().stream().noneMatch(inner -> empty(inner, values))) {
                    optional.parts().forEach(inner -> append(out, inner, values));
                }
            } else {
                append(out, part, values);
            }
        }
        return out.toString();
    }

    private static boolean empty(Part part, Map<String, ?> values) {
        String name = switch (part) {
            case Value value -> value.name();
            case Plural plural -> plural.name();
            default -> null;
        };
        if (name == null) {
            return false;
        }
        Object value = values.get(name);
        return value == null || value instanceof Number number && number.longValue() == 0 || value.toString().isBlank();
    }

    private static void append(StringBuilder out, Part part, Map<String, ?> values) {
        switch (part) {
            case Text text -> out.append(text.text());
            case Value value -> {
                Object content = values.get(value.name());
                out.append(content == null ? "" : content);
            }
            case Plural plural -> {
                Object content = values.get(plural.name());
                out.append(content instanceof Number number && number.longValue() == 1 ? plural.one() : plural.many());
            }
            case Section optional -> optional.parts().forEach(inner -> append(out, inner, values));
        }
    }
}
