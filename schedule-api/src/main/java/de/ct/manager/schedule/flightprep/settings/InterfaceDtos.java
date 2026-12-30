package de.ct.manager.schedule.flightprep.settings;

import java.time.Instant;
import java.util.List;

import de.ct.manager.schedule.flightprep.settings.InterfaceKind.FetchedBy;
import de.ct.manager.schedule.flightprep.settings.InterfaceKind.KeyUse;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public final class InterfaceDtos {

    private InterfaceDtos() {
    }

    /** {@code encryptionAvailable}: whether a key can be stored at all. */
    public record Interfaces(List<InterfaceStatus> interfaces, boolean encryptionAvailable) {
    }

    /**
     * Never the key itself. {@code unreadable}: the stored key cannot be decrypted. {@code loading}: its data is being loaded
     * right now, {@code dataLoadedAt}: when the stored data was loaded. {@code failingSince}: every attempt since then failed.
     */
    public record InterfaceStatus(InterfaceKind kind, String address, String defaultAddress, boolean enabled, FetchedBy fetchedBy, KeyUse keyUse, boolean keySet,
            boolean unreadable, Instant lastSuccessAt, InterfaceError lastError, Instant lastErrorAt, Instant dataLoadedAt, Instant failingSince, boolean loading) {
    }

    /** {@code address} blank: the default. {@code apiKey} blank: the stored one stays, which only works with the address it was entered for. */
    public record InterfaceRequest(
            @Size(max = 500) String address,
            @NotNull Boolean enabled,
            // goes into a header
            @Size(max = 200) @Pattern(regexp = "\\s*[\\x21-\\x7E]*\\s*", message = "must not contain spaces or special characters") String apiKey) {

        @Override
        public String toString() {
            // never log the key
            return "InterfaceRequest[address=" + address + ", enabled=" + enabled + "]";
        }
    }

    /** {@code error} {@code null}: the interface answers as expected. */
    public record CheckResult(InterfaceError error) {
    }
}
