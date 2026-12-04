package de.ct.manager.schedule.plugins.vf;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import de.ct.manager.schedule.authentication.LoginRequest;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.web.server.ResponseStatusException;

import de.ct.manager.schedule.participant.Participant;
import de.ct.manager.schedule.participant.ParticipantDiff;
import de.ct.manager.schedule.participant.ParticipantDiff.AttributeKind;
import de.ct.manager.schedule.participant.ParticipantDiff.AttributeMapping;
import de.ct.manager.schedule.participant.ParticipantDiff.SkipReason;
import de.ct.manager.schedule.participant.ParticipantRepository;
import de.ct.manager.schedule.participant.ParticipantService;
import de.ct.manager.schedule.plan.PlanEntryRepository;
import de.ct.manager.schedule.request.RequestRepository;
import de.ct.manager.schedule.service.Service;
import de.ct.manager.schedule.service.ServiceRepository;
import de.ct.manager.schedule.user.UserRepository;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class VFMemberImportServiceUnitTest {

    @Mock
    VFConnector connector;
    @Mock
    VFApiKeyStore apiKeyStore;
    @Mock
    ParticipantRepository participantRepository;
    @Mock
    ServiceRepository serviceRepository;

    VFMemberImportService importService;

    private final Service winch = service("Windenfahrer", false);
    private final Service instructor = service("Fluglehrer", false);
    private final Service kitchen = service("Küchendienst", true);

    @BeforeEach
    void setUp() {
        ParticipantService participantService = new ParticipantService(participantRepository, serviceRepository,
                org.mockito.Mockito.mock(PlanEntryRepository.class), org.mockito.Mockito.mock(RequestRepository.class),
                org.mockito.Mockito.mock(UserRepository.class));
        importService = new VFMemberImportService(connector, apiKeyStore, participantService, participantRepository, serviceRepository, "Europe/Berlin");
        when(apiKeyStore.isEnabled()).thenReturn(true);
        when(serviceRepository.findAll()).thenReturn(List.of(winch, instructor, kitchen));
        when(participantRepository.findByEmail(any())).thenReturn(Optional.empty());
        when(participantRepository.findFirstByEmailIgnoreCase(any())).thenReturn(Optional.empty());
        when(participantRepository.findAll()).thenReturn(List.of());
    }

    private static Service service(String name, boolean addAtImport) {
        Service service = new Service();
        service.setServicename(name);
        service.setAddAtImport(addAtImport);
        return service;
    }

    private static VFMember member(String email, LocalDate birthday, LocalDate end, List<String> functions) {
        return new VFMember("1", "Max", "Powers", email, birthday, LocalDate.of(2015, 3, 1), end, "Aktiv",
                List.of("Mitglied"), List.of("Segelflug"), functions);
    }

    private ParticipantDiff importing(VFMember... members) {
        when(connector.listMembers(any(LoginRequest.class))).thenReturn(List.of(members));
        return importService.importMembers(new VFMemberImportRequest("admin@test.de", "secret", null), "admin@test.de");
    }

    @Test
    void testMembersBecomeParticipantsLikeTheCsvImport() {
        ParticipantDiff diff = importing(member("max@test.de", LocalDate.of(1980, 4, 12), null, List.of("windenfahrer ", "Schatzmeister")));

        Assertions.assertThat(diff.getNewParticipants()).hasSize(1);
        Participant max = diff.getNewParticipants().get(0);
        Assertions.assertThat(max.getLastname()).isEqualTo("Powers");
        Assertions.assertThat(max.getEmail()).isEqualTo("max@test.de");
        Assertions.assertThat(max.getMemberSince()).isEqualTo(LocalDate.of(2015, 3, 1));
        Assertions.assertThat(max.getMinAssignments()).isEqualTo(2);
        Assertions.assertThat(max.getMaxAssignments()).isEqualTo(5);
        // function matched ignoring case and spaces, plus the services added at every import
        Assertions.assertThat(max.getServices()).containsExactly(winch, kitchen);
        Assertions.assertThat(diff.getAttributeMappings()).contains(
                new AttributeMapping(AttributeKind.FUNCTION, "windenfahrer ", 1, "Windenfahrer"),
                new AttributeMapping(AttributeKind.FUNCTION, "Schatzmeister", 1, null));
        // roles and sectors are not mapped, not even to a service of the same name
        Assertions.assertThat(diff.getAttributeMappings()).extracting(AttributeMapping::value).containsExactly("windenfahrer ", "Schatzmeister");
    }

    @Test
    void testMembersThatCannotBeImportedAreSkippedWithTheReason() {
        ParticipantDiff diff = importing(
                member(null, LocalDate.of(1980, 1, 1), null, List.of()),
                member("left@test.de", LocalDate.of(1980, 1, 1), LocalDate.of(2000, 1, 1), List.of()),
                member("nobirthday@test.de", null, null, List.of()),
                member("twice@test.de", LocalDate.of(1980, 1, 1), null, List.of()),
                member("TWICE@test.de", LocalDate.of(1981, 1, 1), null, List.of()));

        Assertions.assertThat(diff.getNewParticipants()).extracting(Participant::getEmail).containsExactly("twice@test.de");
        Assertions.assertThat(diff.getSkippedMembers()).extracting(ParticipantDiff.SkippedMember::reason)
                .containsExactly(SkipReason.NO_EMAIL, SkipReason.LEFT, SkipReason.NO_BIRTHDAY, SkipReason.DUPLICATE_EMAIL);
    }

    @Test
    void testExistingParticipantsAreComparedAndKeepTheirEmailSpelling() {
        Participant existing = new Participant();
        existing.setFirstname("Max");
        existing.setLastname("Powers");
        existing.setEmail("Max@Test.de");
        existing.setDateOfBirth(java.util.Date.from(LocalDate.of(1980, 4, 12).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant()));
        existing.setServices(List.of(kitchen));
        Participant gone = new Participant();
        gone.setEmail("gone@test.de");
        when(participantRepository.findFirstByEmailIgnoreCase("max@test.de")).thenReturn(Optional.of(existing));
        when(participantRepository.findByEmail("Max@Test.de")).thenReturn(Optional.of(existing));
        when(participantRepository.findAll()).thenReturn(List.of(existing, gone));

        ParticipantDiff diff = importing(member("max@test.de", LocalDate.of(1980, 4, 12), null, List.of()));

        // only the entry date is new
        Assertions.assertThat(diff.getUpdatedParticipants()).extracting(Participant::getEmail).containsExactly("Max@Test.de");
        Assertions.assertThat(diff.getMissingParticipants()).containsExactly(gone);
    }

    @Test
    void testErrorsOfVereinsflieger() {
        org.mockito.Mockito.doThrow(new BadCredentialsException("x")).when(connector).listMembers(any(LoginRequest.class));
        assertStatus(HttpStatus.BAD_REQUEST);
        org.mockito.Mockito.doThrow(new VFAccessDeniedException("x")).when(connector).listMembers(any(LoginRequest.class));
        assertStatus(HttpStatus.FORBIDDEN);
        org.mockito.Mockito.doThrow(new RuntimeException("down")).when(connector).listMembers(any(LoginRequest.class));
        assertStatus(HttpStatus.BAD_GATEWAY);
        when(apiKeyStore.isEnabled()).thenReturn(false);
        assertStatus(HttpStatus.CONFLICT);
    }

    @Test
    void testWithoutCredentialsTheSessionOfTheSignInIsUsed() {
        when(connector.listMembers("admin@test.de")).thenReturn(List.of(member("max@test.de", LocalDate.of(1980, 4, 12), null, List.of())));

        Assertions.assertThat(importService.importMembers(null, "admin@test.de").getNewParticipants()).hasSize(1);
        Assertions.assertThat(importService.importMembers(new VFMemberImportRequest(" ", null, null), "admin@test.de").getNewParticipants()).hasSize(1);
        org.mockito.Mockito.verify(connector, org.mockito.Mockito.never()).listMembers(any(LoginRequest.class));
    }

    @Test
    void testWithoutUsableSessionTheCredentialsAreRequired() {
        org.mockito.Mockito.doThrow(new VFSessionExpiredException("x")).when(connector).listMembers("admin@test.de");

        Assertions.assertThatThrownBy(() -> importService.importMembers(null, "admin@test.de"))
                .isInstanceOfSatisfying(ResponseStatusException.class, e -> Assertions.assertThat(e.getStatusCode()).isEqualTo(HttpStatus.PRECONDITION_REQUIRED));
        Assertions.assertThatThrownBy(() -> importService.importMembers(new VFMemberImportRequest("admin@test.de", "", null), "admin@test.de"))
                .isInstanceOfSatisfying(ResponseStatusException.class, e -> Assertions.assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST));
    }

    private void assertStatus(HttpStatus status) {
        Assertions.assertThatThrownBy(() -> importService.importMembers(new VFMemberImportRequest("a@test.de", "x", null), "a@test.de"))
                .isInstanceOfSatisfying(ResponseStatusException.class, e -> Assertions.assertThat(e.getStatusCode()).isEqualTo(status));
    }

    private static VFMember withStatus(String email, String status) {
        return new VFMember("1", "Max", "Powers", email, LocalDate.of(1980, 1, 1), null, null, status, List.of(), List.of(), List.of());
    }

    @Test
    void testOnlyMembersWithAnImportedStatusAreImported() {
        ParticipantDiff diff = importing(
                withStatus("a@test.de", "Aktiv"),
                withStatus("b@test.de", "aktiv  auf Probe"),
                withStatus("c@test.de", "Kombimitglied"),
                withStatus("d@test.de", "Passiv"),
                withStatus("e@test.de", " Passiv (fliegend) "),
                withStatus("f@test.de", "Fördernd"),
                withStatus("g@test.de", "Ehrenmitglied"),
                withStatus("h@test.de", null));

        Assertions.assertThat(diff.getNewParticipants()).extracting(Participant::getEmail)
                .containsExactly("a@test.de", "b@test.de", "c@test.de", "d@test.de", "e@test.de");
        Assertions.assertThat(diff.getSkippedMembers()).extracting(ParticipantDiff.SkippedMember::email, ParticipantDiff.SkippedMember::reason, ParticipantDiff.SkippedMember::status)
                .containsExactly(
                        Assertions.tuple("f@test.de", SkipReason.STATUS, "Fördernd"),
                        Assertions.tuple("g@test.de", SkipReason.STATUS, "Ehrenmitglied"),
                        Assertions.tuple("h@test.de", SkipReason.STATUS, null));
    }

    @Test
    void testMembersSkippedForTheirStatusOrExitCanBeTakenOverOneByOne() {
        ParticipantDiff diff = importing(
                new VFMember("1", "Gerd", "Gönner", "gerd@test.de", LocalDate.of(1960, 1, 1), LocalDate.of(2001, 1, 1), null, "Fördernd",
                        List.of(), List.of(), List.of("Windenfahrer")),
                member("left@test.de", LocalDate.of(1980, 1, 1), LocalDate.of(2000, 1, 1), List.of()),
                withStatus(null, "Fördernd"),
                withStatus("shared@test.de", "Fördernd"),
                withStatus("shared@test.de", "Aktiv"),
                member("nobirthday@test.de", null, null, List.of()));

        Assertions.assertThat(diff.getNewParticipants()).extracting(Participant::getEmail).containsExactly("shared@test.de");
        Participant gerd = diff.getSkippedMembers().get(0).participant();
        Assertions.assertThat(gerd.getEmail()).isEqualTo("gerd@test.de");
        Assertions.assertThat(gerd.getMemberSince()).isEqualTo(LocalDate.of(2001, 1, 1));
        Assertions.assertThat(gerd.getServices()).containsExactly(winch, kitchen);
        Assertions.assertThat(diff.getSkippedMembers().get(1).participant()).isNotNull();
        // no e-mail, e-mail of an imported member, no birthday
        Assertions.assertThat(diff.getSkippedMembers().subList(2, 5)).allSatisfy(skipped -> Assertions.assertThat(skipped.participant()).isNull());
        // skipped members are not part of the mapping
        Assertions.assertThat(diff.getAttributeMappings()).extracting(AttributeMapping::value).doesNotContain("Windenfahrer");
    }

    @Test
    void testOnlyFunctionsAssignServicesNotRolesOrSectors() {
        Service glider = service("Segelflug", false);
        Service member = service("Mitglied", false);
        when(serviceRepository.findAll()).thenReturn(List.of(winch, glider, member));

        // member(...) has the role "Mitglied" and the sector "Segelflug"
        ParticipantDiff diff = importing(member("max@test.de", LocalDate.of(1980, 4, 12), null, List.of("Windenfahrer")));

        Assertions.assertThat(diff.getNewParticipants().get(0).getServices()).containsExactly(winch);
    }
}
