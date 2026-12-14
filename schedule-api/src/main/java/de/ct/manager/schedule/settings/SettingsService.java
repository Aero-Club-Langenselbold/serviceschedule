package de.ct.manager.schedule.settings;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import de.ct.manager.schedule.tenant.ClubModule;
import de.ct.manager.schedule.tenant.ModuleAccess;
import de.ct.manager.schedule.util.SavedEntities;

@Service
public class SettingsService {

    private final SettingsRepository settingsRepository;
    private final CommonSettingsRepository commonSettingsRepository;
    private final ModuleAccess modules;

    public SettingsService(SettingsRepository settingsRepository, CommonSettingsRepository commonSettingsRepository, ModuleAccess modules) {
        this.settingsRepository = settingsRepository;
        this.commonSettingsRepository = commonSettingsRepository;
        this.modules = modules;
    }

    public SelectedState getSelectedState() {
        return settingsRepository.findAll().stream().findFirst().orElse(null);
    }

    public SelectedState saveSelectedState(SelectedState selectedState) {
        Country country = settingsRepository.findCountryById(selectedState.getCountry().getId()).orElseThrow();
        State state = settingsRepository.findStateById(selectedState.getState().getId()).orElseThrow();
        settingsRepository.deleteAll();
        // always a new row, whatever is sent
        selectedState.setId(UUID.randomUUID().toString());
        selectedState.setVersion(null);

        selectedState.setCountry(country);
        selectedState.setState(state);

        return settingsRepository.save(selectedState);
    }

    public List<Country> findAllCountries() {
        return settingsRepository.findAllCountries().orElse(Collections.emptyList());
    }

    public List<State> findAllStatesByCountry(String countryId) {
        Country country = settingsRepository.findCountryById(countryId).orElseThrow();
        return settingsRepository.findAllStatesByCountry(country).orElse(Collections.emptyList());
    }

    public String getCommonSettingValue(String key) {
        Optional<CommonSettings> setting = commonSettingsRepository.findSettingByKey(key);

        if (setting.isPresent()) {
            return setting.get().getSettingValue();
        } else {
            return null;
        }
    }

    /**
     * The common settings of administrators: all but the ones of the service plans ({@link SettingConstants#SCHEDULE_KEYS}).
     * The password of the alarm system belongs to its module; with it, it is listed also before it was saved once.
     */
    public List<CommonSettings> getAllCommonSettings() {
        boolean alarm = modules.isActive(ClubModule.ALARM);
        List<CommonSettings> stored = commonSettingsRepository.findAll(Sort.by("settingKey").descending());
        boolean missing = alarm && stored.stream().noneMatch(setting -> SettingConstants.ALARM_PASSWORD.equals(setting.getSettingKey()));
        return Stream.concat(stored.stream(), missing ? Stream.of(new CommonSettings(SettingConstants.ALARM_PASSWORD, "")) : Stream.empty())
                .filter(commonSetting -> alarm || !SettingConstants.ALARM_PASSWORD.equals(commonSetting.getSettingKey()))
                .filter(commonSetting -> !SettingConstants.SCHEDULE_KEYS.contains(commonSetting.getSettingKey()))
                .filter(commonSetting -> !SettingConstants.INTERNAL_KEYS.contains(commonSetting.getSettingKey()))
                .toList();
    }

    /** The common settings of the service plans, in the order of {@link SettingConstants#SCHEDULE_KEYS}. */
    public List<CommonSettings> getScheduleSettings() {
        return SettingConstants.SCHEDULE_KEYS.stream()
                .map(key -> commonSettingsRepository.findSettingByKey(key).or(() -> defaultSetting(key)))
                .flatMap(Optional::stream)
                .toList();
    }

    /** The default range is listed also before it was saved once, with the values that apply. */
    private Optional<CommonSettings> defaultSetting(String key) {
        if (SettingConstants.DEFAULT_MIN_ASSIGNMENTS.equals(key)) {
            return Optional.of(new CommonSettings(key, String.valueOf(ServiceRangeDefaults.FALLBACK.minAssignments())));
        }
        if (SettingConstants.DEFAULT_MAX_ASSIGNMENTS.equals(key)) {
            return Optional.of(new CommonSettings(key, String.valueOf(ServiceRangeDefaults.FALLBACK.maxAssignments())));
        }
        return Optional.empty();
    }

    /**
     * Saves values of the service plan settings, looked up by key (ids in the request are ignored, so no other setting
     * can be overwritten). Unknown or foreign keys and invalid values are {@code 400}.
     */
    @Transactional
    public List<CommonSettings> saveScheduleSettings(List<CommonSettings> settings) {
        for (CommonSettings setting : settings) {
            String key = setting.getSettingKey();
            if (!SettingConstants.SCHEDULE_KEYS.contains(key)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Not a setting of the service plans: " + key);
            }
            String value = setting.getSettingValue() == null ? "" : setting.getSettingValue().trim();
            if (SettingConstants.MIN_PARTICIPATION_COUNT.equals(key) && !value.matches("\\d{1,3}")) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The minimum number of days must be a number from 0 to 999");
            }
            if (SettingConstants.DEFAULT_MIN_ASSIGNMENTS.equals(key) && !value.matches("\\d{1,2}")) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The default minimum must be a number from 0 to 99");
            }
            if (SettingConstants.DEFAULT_MAX_ASSIGNMENTS.equals(key) && !value.matches("(\\d{1,2})?")) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The default maximum must be empty or a number from 0 to 99");
            }
        }
        // the default range: the minimum never above the maximum, with the values sent or else the stored ones
        String min = valueOf(settings, SettingConstants.DEFAULT_MIN_ASSIGNMENTS);
        String max = valueOf(settings, SettingConstants.DEFAULT_MAX_ASSIGNMENTS);
        if (min != null && max != null && !min.isEmpty() && !max.isEmpty() && Integer.parseInt(min) > Integer.parseInt(max)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The default minimum must not be above the maximum");
        }
        for (CommonSettings setting : settings) {
            String key = setting.getSettingKey();
            String value = setting.getSettingValue() == null ? "" : setting.getSettingValue().trim();
            CommonSettings stored = commonSettingsRepository.findSettingByKey(key).orElseGet(() -> new CommonSettings(key, null));
            stored.setSettingValue(value);
            commonSettingsRepository.save(stored);
        }
        return getScheduleSettings();
    }

    /** The value of a schedule setting as sent, else as stored (trimmed); {@code null} if neither. */
    private String valueOf(List<CommonSettings> sent, String key) {
        return sent.stream()
                .filter(setting -> key.equals(setting.getSettingKey()))
                .map(setting -> setting.getSettingValue() == null ? "" : setting.getSettingValue().trim())
                .findFirst()
                .orElseGet(() -> commonSettingsRepository.findSettingByKey(key).map(stored -> stored.getSettingValue() == null ? "" : stored.getSettingValue().trim()).orElse(null));
    }

    /**
     * The range of services per plan for a newly given service (settings {@code default_min_assignments} /
     * {@code default_max_assignments}, empty maximum = no limit); {@link ServiceRangeDefaults#FALLBACK} where a value is
     * missing or invalid.
     */
    public ServiceRangeDefaults serviceRangeDefaults() {
        String min = commonSettingsRepository.findSettingByKey(SettingConstants.DEFAULT_MIN_ASSIGNMENTS)
                .map(CommonSettings::getSettingValue).map(String::trim).orElse(null);
        String max = commonSettingsRepository.findSettingByKey(SettingConstants.DEFAULT_MAX_ASSIGNMENTS)
                .map(CommonSettings::getSettingValue).map(String::trim).orElse(null);
        int minimum = min != null && min.matches("\\d{1,2}") ? Integer.parseInt(min) : ServiceRangeDefaults.FALLBACK.minAssignments();
        Integer maximum;
        if (max == null || !max.matches("(\\d{1,2})?")) {
            maximum = ServiceRangeDefaults.FALLBACK.maxAssignments();
        } else {
            maximum = max.isEmpty() ? null : Integer.valueOf(max);
        }
        return maximum != null && maximum < minimum ? ServiceRangeDefaults.FALLBACK : new ServiceRangeDefaults(minimum, maximum);
    }

    public List<CommonSettings> saveCommonSettings(List<CommonSettings> commonSettings) {
        // the settings of the service plans are saved with saveScheduleSettings
        if (commonSettings.stream().anyMatch(setting -> SettingConstants.SCHEDULE_KEYS.contains(setting.getSettingKey()))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Settings of the service plans are saved in their own tab");
        }
        // settings with their own endpoint (e.g. the Vereinsflieger API key), also not overwritten through their id
        for (CommonSettings setting : commonSettings) {
            boolean internal = SettingConstants.INTERNAL_KEYS.contains(setting.getSettingKey())
                    || (setting.getId() != null && commonSettingsRepository.findById(setting.getId())
                            .map(stored -> SettingConstants.INTERNAL_KEYS.contains(stored.getSettingKey())
                                    || SettingConstants.SCHEDULE_KEYS.contains(stored.getSettingKey()))
                            .orElse(false));
            if (internal) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "This setting cannot be saved here");
            }
            SavedEntities.checkId(setting, commonSettingsRepository, "Setting");
        }
        return commonSettingsRepository.saveAll(commonSettings);
    }

    public List<LocalDate> calculateHolidayDates(List<Holiday> holidays, LocalDate dateFrom, LocalDate dateTo) {
        if (dateFrom == null || dateTo == null || holidays == null || holidays.isEmpty() || dateFrom.isAfter(dateTo)) {
            return Collections.emptyList();
        }

        List<LocalDate> holidayDates = new ArrayList<>();

        int yearFrom = dateFrom.getYear();
        int yearTo = dateTo.getYear();

        while (yearFrom <= yearTo) {
            LocalDate easter = calculateEaster(yearFrom);

            for (Holiday holiday : holidays) {
                LocalDate holidayDate = null;
                if (holiday.getDate() != null) {
                    // date is in format MM-DD
                    String[] dateParts = holiday.getDate().split("-");
                    int month = Integer.parseInt(dateParts[0]);
                    int day = Integer.parseInt(dateParts[1]);
                    holidayDate = LocalDate.of(yearFrom, month, day);
                } else if (holiday.getFormula() != null) {
                    switch (holiday.getFormula()) {
                        case EASTER_FRIDAY:
                            holidayDate = easter.minusDays(2);
                            break;
                        case EASTER_MONDAY:
                            holidayDate = easter.plusDays(1);
                            break;
                        case ASCENSION_DAY:
                            holidayDate = easter.plusDays(39);
                            break;
                        case CORPUS_CHRISTI:
                            holidayDate = easter.plusDays(60);
                            break;
                        case REPENTANCE_PRAYER:
                            LocalDate november23 = LocalDate.of(yearFrom, 11, 23);
                            holidayDate = november23.minusDays((november23.getDayOfWeek().getValue() + 4) % 7);
                            break;
                        case WHIT_MONDAY:
                            holidayDate = easter.plusDays(50);
                            break;
                        default:
                            break;
                    }
                }

                if (holidayDate != null && !holidayDate.isBefore(dateFrom)
                        && !holidayDate.isAfter(dateTo)) {
                    holidayDates.add(holidayDate);
                }
            }

            yearFrom++;
        }

        return holidayDates;
    }

    private LocalDate calculateEaster(int year) {
        int a = year % 19;
        int b = year % 4;
        int c = year % 7;
        int k = year / 100;
        int p = (13 + 8*k) / 25;
        int q = k / 4;
        int M = (15 - p + k - q) % 30;
        int N = (4 + k - q) % 7;
        int d = (19*a + M) % 30;
        int e = (2*b + 4*c + 6*d + N) % 7;

        if (d==29 && e == 6) {
            return LocalDate.of(year, 4, 19);
        } else if (d==28 && e==6 && ((11*M + 11)%30 < 10)) {
            return LocalDate.of(year, 4, 18);
        }

        int H = 22 + d + e;
        if (H <= 31) {
            return LocalDate.of(year, 3, H);
        }
        return LocalDate.of(year, 4, H-31);
    }
}
