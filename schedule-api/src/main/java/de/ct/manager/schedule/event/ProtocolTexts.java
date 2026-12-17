package de.ct.manager.schedule.event;

import java.text.MessageFormat;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.ResourceBundle;

/** The texts of the minutes ({@code protocol/messages_<language>.properties}) with the dates and numbers of the language. */
final class ProtocolTexts {

    static final List<Locale> LANGUAGES = List.of(Locale.GERMANY, Locale.UK);

    private final ResourceBundle bundle;
    private final Locale locale;
    private final DateTimeFormatter day;
    private final DateTimeFormatter time;

    private ProtocolTexts(Locale locale) {
        this.locale = locale;
        this.bundle = ResourceBundle.getBundle("protocol/messages", Locale.of(locale.getLanguage()), ResourceBundle.Control.getNoFallbackControl(ResourceBundle.Control.FORMAT_PROPERTIES));
        this.day = DateTimeFormatter.ofPattern(locale.equals(Locale.GERMANY) ? "d. MMMM yyyy" : "d MMMM yyyy", locale);
        this.time = DateTimeFormatter.ofPattern("HH:mm", locale);
    }

    static Optional<ProtocolTexts> of(String language) {
        return LANGUAGES.stream().filter(locale -> locale.getLanguage().equals(language)).findFirst().map(ProtocolTexts::new);
    }

    Locale locale() {
        return locale;
    }

    String get(String key, Object... values) {
        // the values as they are: MessageFormat would group the digits of numbers
        Object[] texts = new Object[values.length];
        for (int i = 0; i < values.length; i++) {
            texts[i] = String.valueOf(values[i]);
        }
        return new MessageFormat(bundle.getString(key), locale).format(texts);
    }

    String yesNo(boolean value) {
        return get(value ? "yes" : "no");
    }

    String day(LocalDate date) {
        return day.format(date);
    }

    String time(LocalDateTime moment) {
        return get("time", time.format(moment));
    }

    String dayTime(LocalDateTime moment) {
        return day(moment.toLocalDate()) + ", " + time(moment);
    }

    String percent(int votes, int base) {
        NumberFormat format = NumberFormat.getNumberInstance(locale);
        format.setMinimumFractionDigits(1);
        format.setMaximumFractionDigits(1);
        return get("percent", format.format(base == 0 ? 0 : votes * 100.0 / base));
    }
}
