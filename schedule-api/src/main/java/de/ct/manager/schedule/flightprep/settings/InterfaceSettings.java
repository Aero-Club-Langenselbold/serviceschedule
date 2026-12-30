package de.ct.manager.schedule.flightprep.settings;

import java.net.URI;
import java.net.URISyntaxException;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ResponseStatusException;

import de.ct.manager.schedule.flightprep.settings.InterfaceDtos.InterfaceRequest;
import de.ct.manager.schedule.flightprep.settings.InterfaceDtos.InterfaceStatus;
import de.ct.manager.schedule.flightprep.settings.InterfaceDtos.Interfaces;
import de.ct.manager.schedule.flightprep.settings.InterfaceKind.FetchedBy;
import de.ct.manager.schedule.flightprep.settings.InterfaceKind.KeyUse;
import de.ct.manager.schedule.notification.NotificationService;
import de.ct.manager.schedule.tenant.CurrentTenant;
import de.ct.manager.schedule.util.SecretCipher;
import lombok.extern.slf4j.Slf4j;

/**
 * The interfaces of the current club: addresses, keys and how reading them went. Keys are stored encrypted, never
 * returned and only sent to the address they were entered for.
 */
@Service
@Slf4j
public class InterfaceSettings {

    /** Where to read and the key to do so, if there is one. */
    public record Connection(String address, Optional<String> apiKey) {

        @Override
        public String toString() {
            return "Connection[address=" + address + "]";
        }
    }

    /** Failures over such a time are reported: the second night of the aviation data, most of a day for the others. */
    private static final Duration REPORTED_AFTER = Duration.ofHours(20);

    private final FlightPrepInterfaceRepository repository;
    private final SecretCipher cipher;
    private final CurrentTenant currentTenant;
    private final NotificationService notifications;

    public InterfaceSettings(FlightPrepInterfaceRepository repository, SecretCipher cipher, CurrentTenant currentTenant, NotificationService notifications) {
        this.notifications = notifications;
        this.repository = repository;
        this.cipher = cipher;
        this.currentTenant = currentTenant;
    }

    @Transactional(readOnly = true)
    public FlightPrepInterface get(InterfaceKind kind) {
        return repository.findByKind(kind).orElseGet(() -> new FlightPrepInterface(kind));
    }

    /** {@code loading}: which interfaces are being read right now. */
    @Transactional(readOnly = true)
    public Interfaces list(Predicate<InterfaceKind> loading) {
        Map<InterfaceKind, FlightPrepInterface> stored = repository.findAll().stream().collect(Collectors.toMap(FlightPrepInterface::getKind, Function.identity()));
        List<InterfaceStatus> interfaces = Arrays.stream(InterfaceKind.values()).map(kind -> stored.getOrDefault(kind, new FlightPrepInterface(kind)))
                .map(setting -> status(setting, loading.test(setting.getKind()))).toList();
        return new Interfaces(interfaces, cipher.isAvailable());
    }

    private InterfaceStatus status(FlightPrepInterface setting, boolean loading) {
        InterfaceKind kind = setting.getKind();
        return new InterfaceStatus(kind, setting.effectiveAddress(), kind.defaultAddress(), setting.isEnabled(), kind.fetchedBy(), kind.keyUse(), setting.getApiKey() != null,
                setting.getApiKey() != null && key(setting).isEmpty(), setting.getLastSuccessAt(), setting.getLastError(), setting.getLastErrorAt(), setting.getDataLoadedAt(), setting.getFailingSince(), loading);
    }

    /** What to read, empty while it is switched off or lacks its key. */
    @Transactional(readOnly = true)
    public Optional<Connection> connection(InterfaceKind kind) {
        FlightPrepInterface setting = get(kind);
        Optional<String> key = key(setting);
        // a key that is there but unreadable must not silently become a request without one
        boolean keyMissing = key.isEmpty() && (kind.keyUse() == KeyUse.REQUIRED || setting.getApiKey() != null);
        return setting.isEnabled() && !keyMissing ? Optional.of(new Connection(setting.effectiveAddress(), key)) : Optional.empty();
    }

    /**
     * {@code 400} for an address that is not allowed or a key nobody needs, {@code 409} without encryption key, {@code 428}
     * for a new address without the key, which would otherwise go to somebody else.
     */
    @Transactional
    public void save(InterfaceKind kind, InterfaceRequest request) {
        FlightPrepInterface setting = get(kind);
        String address = StringUtils.hasText(request.address()) ? checkAddress(kind, request.address().strip()) : null;
        if (kind.defaultAddress().equals(address)) {
            address = null;
        }
        String before = setting.effectiveAddress();
        setting.setAddress(address);
        setting.setEnabled(request.enabled());
        if (StringUtils.hasText(request.apiKey())) {
            if (kind.keyUse() == KeyUse.NONE) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "This interface needs no key");
            }
            if (!cipher.isAvailable()) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "No encryption key configured, the API key cannot be stored");
            }
            setting.setApiKey(cipher.encryptForTenant(request.apiKey().strip(), currentTenant.id(), context(kind)));
        } else if (setting.getApiKey() != null && !before.equals(setting.effectiveAddress())) {
            throw new ResponseStatusException(HttpStatus.PRECONDITION_REQUIRED, "A new address needs the key again");
        }
        if (StringUtils.hasText(request.apiKey()) || !before.equals(setting.effectiveAddress())) {
            // said something about the former address or key
            forgetAttempts(setting);
        } else if (!request.enabled()) {
            worksAgain(setting);
        }
        repository.saveAndFlush(setting);
    }

    /** Back to the default address, switched on. The key of another address goes with it. */
    @Transactional
    public void reset(InterfaceKind kind) {
        repository.findByKind(kind).ifPresent(setting -> {
            if (setting.getAddress() != null) {
                setting.setAddress(null);
                setting.setApiKey(null);
                forgetAttempts(setting);
            }
            setting.setEnabled(true);
        });
    }

    @Transactional
    public void removeKey(InterfaceKind kind) {
        repository.findByKind(kind).ifPresent(setting -> {
            setting.setApiKey(null);
            forgetAttempts(setting);
        });
    }

    /** Also for one that is no longer read: what was reported about it is no news any more. */
    private void worksAgain(FlightPrepInterface setting) {
        setting.setFailingSince(null);
        if (setting.isFailureReported()) {
            setting.setFailureReported(false);
            if (repository.findAll().stream().noneMatch(FlightPrepInterface::isFailureReported)) {
                notifications.flightDataBack();
            }
        }
    }

    private void forgetAttempts(FlightPrepInterface setting) {
        setting.setLastSuccessAt(null);
        setting.setLastError(null);
        setting.setLastErrorAt(null);
        worksAgain(setting);
    }

    /** The interface was read; {@code dataLoaded}: and its data replaced the stored one. */
    @Transactional
    public void succeeded(InterfaceKind kind, boolean dataLoaded) {
        FlightPrepInterface setting = get(kind);
        Instant now = Instant.now();
        setting.setLastSuccessAt(now);
        setting.setLastError(null);
        setting.setLastErrorAt(null);
        worksAgain(setting);
        if (dataLoaded) {
            setting.setDataLoadedAt(now);
        }
        repository.save(setting);
    }

    /** New data is stored, whatever else went wrong. */
    @Transactional
    public void dataLoaded(InterfaceKind kind) {
        FlightPrepInterface setting = get(kind);
        setting.setDataLoadedAt(Instant.now());
        repository.save(setting);
    }

    @Transactional
    public void failed(InterfaceKind kind, InterfaceError error) {
        FlightPrepInterface setting = get(kind);
        Instant now = Instant.now();
        setting.setLastError(error);
        setting.setLastErrorAt(now);
        if (setting.getFailingSince() == null) {
            setting.setFailingSince(now);
        } else if (!setting.isFailureReported() && !setting.getFailingSince().isAfter(now.minus(REPORTED_AFTER))) {
            setting.setFailureReported(true);
            notifications.flightDataMissing();
        }
        repository.save(setting);
    }

    private static String context(InterfaceKind kind) {
        return "flight_prep_interface." + kind.name();
    }

    private Optional<String> key(FlightPrepInterface setting) {
        if (setting.getApiKey() == null) {
            return Optional.empty();
        }
        try {
            return Optional.of(cipher.decryptForTenant(setting.getApiKey(), currentTenant.id(), context(setting.getKind())));
        } catch (IllegalStateException e) {
            log.error("The stored key of the interface {} cannot be decrypted: {}", setting.getKind(), e.getMessage());
            return Optional.empty();
        }
    }

    /**
     * Only https and a host with a name (no IP address, no "localhost"). Where the name leads is checked with every request
     * ({@code OutboundHttp}), it may change at any time.
     */
    private static String checkAddress(InterfaceKind kind, String address) {
        try {
            URI uri = new URI(address);
            String host = uri.getHost();
            boolean server = kind.fetchedBy() == FetchedBy.SERVER;
            if ("https".equalsIgnoreCase(uri.getScheme()) && host != null && host.matches("(?i)([a-z0-9]([a-z0-9-]*[a-z0-9])?\\.)+[a-z][a-z0-9-]*[a-z0-9]")
                    && uri.getUserInfo() == null && uri.getRawFragment() == null && (!server || uri.getRawQuery() == null)) {
                // paths are appended to the address
                return server && !address.endsWith("/") ? address + "/" : address;
            }
        } catch (URISyntaxException e) {
            // answered below
        }
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Only public https addresses are allowed");
    }
}
