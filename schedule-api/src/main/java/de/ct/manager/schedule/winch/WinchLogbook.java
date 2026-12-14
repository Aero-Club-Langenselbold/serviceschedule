package de.ct.manager.schedule.winch;

import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import de.ct.manager.schedule.tenant.TenantStartTask;
import de.ct.manager.schedule.logbook.LogbookEntry;
import de.ct.manager.schedule.logbook.LogbookEntryRepository;
import de.ct.manager.schedule.logbook.LogbookKind;
import de.ct.manager.schedule.logbook.LogbookMaterial;
import de.ct.manager.schedule.maintenance.MaintenanceAccess;
import de.ct.manager.schedule.maintenance.MaintenanceAccess.Names;
import de.ct.manager.schedule.maintenance.MaintenanceAircraft;
import de.ct.manager.schedule.tenant.ClubModule;
import de.ct.manager.schedule.tenant.ModuleAccess;
import de.ct.manager.schedule.tenant.ModulesChanged;
import de.ct.manager.schedule.user.User;
import de.ct.manager.schedule.util.ClubClock;
import lombok.extern.slf4j.Slf4j;

/**
 * Writes the days of the winch book into the logbook of the winch, the equipment the winch book is linked to (settings).
 * Every day has one entry of the kind {@link LogbookKind#WINCH_BOOK}: summary (launches, incidents), details (remarks,
 * incidents with their answers and material, material that does not work together marked, photos), the winch drivers as performers and the material of the incidents
 * (only listed, the incidents booked it). The winch book calls {@link #sync} after every change of a day, so the entry
 * always shows the day as it is; it is removed with the day. Without a link there are no such entries; linking (or
 * changing the link) writes the entries of all days anew. The texts come from the templates the winch book
 * administrators set ({@link WinchLogbookTexts}); changing them rewrites the entries ({@link #rewriteTexts}).
 * <p>
 * In a club without the module LOGBOOK nothing is written; the entries of before stay and are brought up to date once it
 * is switched on ({@link #modulesChanged}).
 */
@Component
@Slf4j
public class WinchLogbook implements TenantStartTask {

    private static final int MAX_SUMMARY = 200;
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy");

    private final LogbookEntryRepository entryRepository;
    private final WinchBookSettingRepository settingRepository;
    private final WinchDayRepository dayRepository;
    private final WinchIncidentRepository incidentRepository;
    private final WinchPhotoRepository photoRepository;
    private final WinchRopeDayRepository ropeDayRepository;
    private final WinchLaunchCountRepository launchRepository;
    private final WinchTrainingRepository trainingRepository;
    private final WinchLogbookTexts logbookTexts;
    private final MaintenanceAccess access;
    private final ClubClock clock;
    private final ModuleAccess modules;

    public WinchLogbook(LogbookEntryRepository entryRepository, WinchBookSettingRepository settingRepository, WinchDayRepository dayRepository,
            WinchIncidentRepository incidentRepository, WinchPhotoRepository photoRepository, WinchRopeDayRepository ropeDayRepository,
            WinchLaunchCountRepository launchRepository, WinchTrainingRepository trainingRepository, WinchLogbookTexts logbookTexts, MaintenanceAccess access, ClubClock clock,
            ModuleAccess modules) {
        this.entryRepository = entryRepository;
        this.settingRepository = settingRepository;
        this.dayRepository = dayRepository;
        this.incidentRepository = incidentRepository;
        this.photoRepository = photoRepository;
        this.ropeDayRepository = ropeDayRepository;
        this.launchRepository = launchRepository;
        this.trainingRepository = trainingRepository;
        this.logbookTexts = logbookTexts;
        this.access = access;
        this.clock = clock;
        this.modules = modules;
    }

    /** The equipment the winch book is linked to, or null. */
    public MaintenanceAircraft winch() {
        return settingRepository.findCurrent().map(WinchBookSetting::getDefectAircraft).orElse(null);
    }

    /** The id of the logbook entry of a day, null if there is none. */
    public String entryId(WinchDay day) {
        return entryRepository.findByWinchDay(day).map(LogbookEntry::getId).orElse(null);
    }

    /** Writes the entry of a day as the day is now; actor: who changed the day (null when written for all days). */
    public void sync(WinchDay day, User actor) {
        if (!modules.isActive(ClubModule.LOGBOOK)) {
            return;
        }
        MaintenanceAircraft winch = winch();
        Optional<LogbookEntry> existing = entryRepository.findByWinchDay(day);
        if (winch == null) {
            existing.ifPresent(entryRepository::delete);
            return;
        }
        LogbookEntry entry = existing.orElseGet(() -> {
            LogbookEntry created = new LogbookEntry();
            created.setWinchDay(day);
            created.setCreatedBy(actor);
            return created;
        });
        if (existing.isPresent()) {
            entry.setUpdatedBy(actor);
            entry.setUpdatedAt(Instant.now());
        }
        write(entry, day, winch);
        entryRepository.saveAndFlush(entry);
    }

    /** Before a day is removed: its entry goes too (the database cascades as well). */
    public void remove(WinchDay day) {
        entryRepository.findByWinchDay(day).ifPresent(entry -> {
            entryRepository.delete(entry);
            entryRepository.flush();
        });
    }

    /** After the link changed: the entries of all days are written anew for the linked equipment (or removed). */
    public void rewriteAll() {
        List<LogbookEntry> entries = entryRepository.findAllByWinchDayIsNotNull();
        entryRepository.deleteAll(entries);
        entryRepository.flush();
        if (winch() != null) {
            dayRepository.findAll().forEach(day -> sync(day, null));
        }
        log.info("Wrote the winch book into the logbook anew");
    }

    /**
     * After the administrators changed the texts: every entry is written again with them, in place (same entry, its
     * creator and last change kept, since nobody changed the day).
     */
    public void rewriteTexts() {
        MaintenanceAircraft winch = winch();
        if (winch == null || !modules.isActive(ClubModule.LOGBOOK)) {
            return;
        }
        List<LogbookEntry> entries = entryRepository.findAllByWinchDayIsNotNull();
        entries.forEach(entry -> write(entry, entry.getWinchDay(), winch));
        entryRepository.saveAllAndFlush(entries);
        log.info("Wrote the texts of {} winch book days in the logbook anew", entries.size());
    }

    /** Days of the winch book without logbook entry (e.g. written before the logbook held them) get theirs at start. */
    @Override
    @Transactional
    public void atStart() {
        writeMissing();
    }

    /** With the logbook the days written without it get their entries, the former entries show their day as it is now. */
    @EventListener
    @Transactional
    public void modulesChanged(ModulesChanged change) {
        if (change.switchedOn().contains(ClubModule.LOGBOOK)) {
            rewriteTexts();
            writeMissing();
        }
    }

    private void writeMissing() {
        if (winch() == null || !modules.isActive(ClubModule.LOGBOOK)) {
            return;
        }
        Set<String> written = new HashSet<>(entryRepository.findWinchDayIds());
        List<WinchDay> missing = dayRepository.findAll().stream().filter(day -> !written.contains(day.getId())).toList();
        missing.forEach(day -> sync(day, null));
        if (!missing.isEmpty()) {
            log.info("Wrote {} days of the winch book into the logbook", missing.size());
        }
    }

    /**
     * After a rope was retired: a maintenance entry of its own in the logbook of the winch (today, the administrator as
     * creator and performer) with its totals, the incidents by type and the comment. Unlike the days of the winch book
     * it is an ordinary entry, editable and deletable like any other, and not rewritten when the texts change. Without a
     * link or the module LOGBOOK there is no logbook of the winch, so nothing is written. Answers the entry, or null.
     */
    public LogbookEntry retired(WinchRopeRetirement retirement, User actor) {
        MaintenanceAircraft winch = winch();
        if (winch == null || !modules.isActive(ClubModule.LOGBOOK)) {
            return null;
        }
        Texts texts = new Texts(logbookTexts.parsed());
        String summary = texts.render(WinchLogbookText.ROPE_RETIRED, values("rope", retirement.getRopeName(), "launches", retirement.getLaunches())).strip();
        if (summary.isEmpty()) {
            // only without a stored template; the entry needs a summary
            summary = retirement.getRopeName();
        }
        List<String> lines = new ArrayList<>();
        texts.add(lines, WinchLogbookText.ROPE_RETIRED_USE, values("from", retirement.getUsedFrom() != null ? DATE.format(retirement.getUsedFrom()) : null,
                "to", DATE.format(retirement.getUsedTo()), "days", retirement.getDays(), "launches", retirement.getLaunches()));
        int incidents = retirement.getIncidents().stream().mapToInt(WinchRetiredIncidents::getIncidents).sum();
        if (incidents > 0) {
            texts.add(lines, WinchLogbookText.ROPE_RETIRED_INCIDENTS, values("incidents", incidents, "types", retirement.getIncidents().stream()
                    .map(row -> row.getIncidents() + "× " + row.getTypeName()).collect(Collectors.joining(", "))));
        }
        if (retirement.getComment() != null) {
            texts.add(lines, WinchLogbookText.ROPE_RETIRED_COMMENT, values("comment", retirement.getComment()));
        }

        LogbookEntry entry = new LogbookEntry();
        entry.setAircraft(winch);
        entry.setDate(retirement.getUsedTo());
        entry.setKind(LogbookKind.MAINTENANCE);
        entry.setSummary(summary.length() <= MAX_SUMMARY ? summary : summary.substring(0, MAX_SUMMARY - 1) + "…");
        entry.setDetails(lines.isEmpty() ? null : String.join("\n", lines));
        entry.setCreatedBy(actor);
        if (actor != null) {
            entry.getPerformers().add(actor);
        }
        return entryRepository.saveAndFlush(entry);
    }

    // --- the content of the entry

    private void write(LogbookEntry entry, WinchDay day, MaintenanceAircraft winch) {
        List<WinchIncident> incidents = incidentRepository.findAllByDayOrderByCreatedAt(day);
        List<WinchPhoto> photos = photoRepository.findAllByDayOrderByUploadedAt(day);
        List<WinchRopeDay> remarks = ropeDayRepository.findAllByDay(day);
        Map<String, Integer> launches = launchRepository.findAllByDay(day).stream()
                .collect(Collectors.toMap(count -> count.getRope().getId(), WinchLaunchCount::getLaunches));

        Names names = access.names(incidents.stream().map(WinchIncident::getDriver).toList());
        Map<String, WinchRope> ropes = new LinkedHashMap<>();
        Stream.of(incidents.stream().map(WinchIncident::getRope), photos.stream().map(WinchPhoto::getRope), remarks.stream().map(WinchRopeDay::getRope),
                launchRepository.findAllByDay(day).stream().map(WinchLaunchCount::getRope))
                .flatMap(Function.identity())
                .sorted(Comparator.comparingInt(WinchRope::getPosition).thenComparing(WinchRope::getName))
                .forEach(rope -> ropes.putIfAbsent(rope.getId(), rope));

        Texts texts = new Texts(logbookTexts.parsed());
        int launchTotal = launches.values().stream().mapToInt(Integer::intValue).sum();
        entry.setAircraft(winch);
        entry.setDate(day.getDate());
        entry.setKind(LogbookKind.WINCH_BOOK);
        entry.setSummary(summary(texts, launchTotal, incidents));
        entry.setDetails(details(texts, day, ropes.values(), launches, incidents, photos, remarks, names, trainingRepository.findAllByDayOrderByCreatedAt(day)));
        // compared by id: a driver may be a proxy here and the loaded entity there, which do not equal each other
        Set<String> drivers = day.getDrivers().stream().map(User::getId).collect(Collectors.toSet());
        entry.getPerformers().removeIf(user -> !drivers.contains(user.getId()));
        Set<String> performers = entry.getPerformers().stream().map(User::getId).collect(Collectors.toSet());
        day.getDrivers().stream().filter(user -> !performers.contains(user.getId())).forEach(entry.getPerformers()::add);
        writeMaterials(entry, incidents);
        entry.setIncompatibleMaterial(incidents.stream().flatMap(incident -> incident.getMaterials().stream()).anyMatch(WinchIncidentMaterial::isIncompatible));
    }

    /** The templates of the administrators; a missing one renders nothing, so its line is left out. */
    private record Texts(Map<WinchLogbookText, LogbookTemplate> templates) {

        String render(WinchLogbookText key, Map<String, ?> values) {
            LogbookTemplate template = templates.get(key);
            return template == null ? "" : template.render(values);
        }

        /** Adds the rendered line unless it is empty. */
        void add(List<String> lines, WinchLogbookText key, Map<String, ?> values) {
            String line = render(key, values);
            if (!line.isBlank()) {
                lines.add(line);
            }
        }
    }

    private static Map<String, Object> values(Object... pairs) {
        Map<String, Object> values = new HashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            values.put((String) pairs[i], pairs[i + 1]);
        }
        return values;
    }

    private static String summary(Texts texts, int launches, List<WinchIncident> incidents) {
        List<String> parts = new ArrayList<>();
        if (launches > 0) {
            parts.add(texts.render(WinchLogbookText.SUMMARY_LAUNCHES, values("launches", launches)));
        }
        if (!incidents.isEmpty()) {
            Set<String> types = incidents.stream().map(incident -> incident.getType().getName()).collect(Collectors.toCollection(LinkedHashSet::new));
            parts.add(texts.render(WinchLogbookText.SUMMARY_INCIDENTS, values("incidents", incidents.size(), "types", String.join(", ", types))));
        }
        parts.removeIf(String::isBlank);
        String summary = texts.render(WinchLogbookText.SUMMARY, values("parts", String.join(", ", parts))).strip();
        if (summary.isEmpty()) {
            // only without any stored template; the entry needs a summary
            summary = String.join(", ", parts).isEmpty() ? "–" : String.join(", ", parts);
        }
        return summary.length() <= MAX_SUMMARY ? summary : summary.substring(0, MAX_SUMMARY - 1) + "…";
    }

    private String details(Texts texts, WinchDay day, Iterable<WinchRope> ropes, Map<String, Integer> launches, List<WinchIncident> incidents,
            List<WinchPhoto> photos, List<WinchRopeDay> remarks, Names names, List<WinchTraining> trainings) {
        List<String> blocks = new ArrayList<>();
        if (day.getRemark() != null) {
            texts.add(blocks, WinchLogbookText.DAY_REMARK, values("remark", day.getRemark()));
        }
        for (WinchRope rope : ropes) {
            List<String> lines = new ArrayList<>();
            texts.add(lines, WinchLogbookText.ROPE, values("rope", rope.getName(), "launches", launches.getOrDefault(rope.getId(), 0)));
            incidents.stream().filter(incident -> incident.getRope().getId().equals(rope.getId())).forEach(incident -> {
                String driver = Optional.ofNullable(names.of(incident.getDriver())).map(person -> person.name()).orElse(null);
                texts.add(lines, WinchLogbookText.INCIDENT, values("time", TIME.format(incident.getCreatedAt().atZone(clock.zone())), "type",
                        incident.getType().getName(), "driver", driver, "comment", incident.getComment()));
                incident.getAnswers().forEach(answer -> texts.add(lines, WinchLogbookText.ANSWER,
                        values("question", answer.getQuestion(), "answer", answerText(texts, answer))));
                if (!incident.getMaterials().isEmpty()) {
                    texts.add(lines, WinchLogbookText.INCIDENT_MATERIAL,
                            values("material", incident.getMaterials().stream().map(WinchIncidentMaterial::label).collect(Collectors.joining(", "))));
                }
                if (incident.getMaterials().stream().anyMatch(WinchIncidentMaterial::isIncompatible)) {
                    texts.add(lines, WinchLogbookText.INCOMPATIBLE_MATERIAL, values("material", incident.getMaterials().stream()
                            .filter(WinchIncidentMaterial::isIncompatible).map(WinchIncidentMaterial::getItemName).distinct().collect(Collectors.joining(", "))));
                }
            });
            remarks.stream().filter(remark -> remark.getRope().getId().equals(rope.getId()) && remark.getRemark() != null)
                    .forEach(remark -> texts.add(lines, WinchLogbookText.ROPE_REMARK, values("remark", remark.getRemark())));
            long photoCount = photos.stream().filter(photo -> photo.getRope().getId().equals(rope.getId())).count();
            if (photoCount > 0) {
                texts.add(lines, WinchLogbookText.PHOTOS, values("photos", photoCount));
            }
            if (!lines.isEmpty()) {
                blocks.add(String.join("\n", lines));
            }
        }
        if (!trainings.isEmpty()) {
            List<String> lines = new ArrayList<>();
            texts.add(lines, WinchLogbookText.TRAINING_HEADER, Map.of());
            trainings.forEach(training -> texts.add(lines, WinchLogbookText.TRAINING, values("student", training.getStudent().getFullname(),
                    "launches", training.getLaunches(),
                    "instructor", training.getInstructor() != null ? training.getInstructor().getFullname() : training.getInstructorName())));
            if (!lines.isEmpty()) {
                blocks.add(String.join("\n", lines));
            }
        }
        return blocks.isEmpty() ? null : String.join("\n\n", blocks);
    }

    /** Yes/no as the administrators wrote them, everything else as entered. */
    private static String answerText(Texts texts, WinchIncidentAnswer answer) {
        if (answer.getAnswerType() == WinchAnswerType.YES_NO) {
            return texts.render("YES".equals(answer.getAnswer()) ? WinchLogbookText.ANSWER_YES : WinchLogbookText.ANSWER_NO, Map.of());
        }
        return answer.getAnswer();
    }

    /** The material of all incidents of the day, one line per item; only listed, the incidents booked it. */
    private static void writeMaterials(LogbookEntry entry, List<WinchIncident> incidents) {
        Map<String, LogbookMaterial> lines = new LinkedHashMap<>();
        incidents.stream().flatMap(incident -> incident.getMaterials().stream()).forEach(material -> {
            String key = material.getItem() != null ? material.getItem().getId() : material.getItemName() + "|" + material.getUnit();
            LogbookMaterial line = lines.computeIfAbsent(key, ignored -> {
                LogbookMaterial created = new LogbookMaterial();
                created.setEntry(entry);
                created.setItem(material.getItem());
                created.setItemName(material.getItemName());
                created.setUnit(material.getUnit());
                return created;
            });
            if (material.getQuantity() != null) {
                line.setQuantity((line.getQuantity() == null ? 0 : line.getQuantity()) + material.getQuantity());
            }
        });
        entry.getMaterials().clear();
        int position = 0;
        for (LogbookMaterial line : lines.values()) {
            line.setPosition(position++);
            entry.getMaterials().add(line);
        }
    }
}
