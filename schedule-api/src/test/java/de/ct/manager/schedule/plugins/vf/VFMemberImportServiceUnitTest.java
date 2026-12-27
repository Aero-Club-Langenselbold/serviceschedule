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

import de.ct.manager.schedule.participant.MemberStatus;
import de.ct.manager.schedule.participant.MemberStatusRepository;
import de.ct.manager.schedule.participant.MemberStatusService;
import de.ct.manager.schedule.participant.Participant;
import de.ct.manager.schedule.participant.ParticipantDiff;
import de.ct.manager.schedule.participant.ParticipantDiff.AttributeKind;
import de.ct.manager.schedule.participant.ParticipantDiff.AttributeMapping;
import de.ct.manager.schedule.participant.ParticipantDiff.SkipReason;
import de.ct.manager.schedule.participant.ParticipantRepository;
import de.ct.manager.schedule.participant.ParticipantService;
import de.ct.manager.schedule.plan.PlanEntryRepository;
import de.ct.manager.schedule.service.Service;
import de.ct.manager.schedule.service.ServiceRepository;
import de.ct.manager.schedule.user.UserRepository;
import de.ct.manager.schedule.util.ClubClock;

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
    @Mock
    MemberStatusRepository memberStatusRepository;

    VFMemberImportService importService;

    private final Service winch = service("Windenfahrer", false);
    private final Service instructor = service("Fluglehrer", false);
    private final Service kitchen = service("Küchendienst", true);

    @BeforeEach
    void setUp() {
        MemberStatusService memberStatusService = new MemberStatusService(memberStatusRepository);
        ParticipantService participantService = new ParticipantService(participantRepository, serviceRepository,
                org.mockito.Mockito.mock(PlanEntryRepository.class),
                org.mockito.Mockito.mock(UserRepository.class), org.mockito.Mockito.mock(de.ct.manager.schedule.user.MembershipService.class), memberStatusService,
                new de.ct.manager.schedule.settings.SettingsService(org.mockito.Mockito.mock(de.ct.manager.schedule.settings.SettingsRepository.class), org.mockito.Mockito.mock(de.ct.manager.schedule.settings.CommonSettingsRepository.class),
                        org.mockito.Mockito.mock(de.ct.manager.schedule.tenant.ModuleAccess.class)),
                org.mockito.Mockito.mock(de.ct.manager.schedule.user.MemberAccounts.class));
        importService = new VFMemberImportService(connector, apiKeyStore, participantService, participantRepository, serviceRepository,
                memberStatusService, new ClubClock("Europe/Berlin"));
        // as the schedule administrators configured them: "Fördernd" is not on the plans, "Ehrenmitglied" is unknown
        when(memberStatusRepository.findAll()).thenReturn(List.of(
                new MemberStatus("Aktiv", true, true, 0), new MemberStatus("Aktiv auf Probe", true, true, 1),
                new MemberStatus("Kombimitglied", true, true, 2), new MemberStatus("Passiv", true, false, 3),
                new MemberStatus("Passiv (fliegend)", true, false, 4), new MemberStatus("Fördernd", false, false, 5)));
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
        return new VFMember("1", "Max", "Powers", email, "0173 1234567", null, birthday, LocalDate.of(2015, 3, 1), end, "Aktiv",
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
        // every service with the default range of 2 to 5 per plan
        Assertions.assertThat(max.getParticipantServices()).allSatisfy(ps -> {
            Assertions.assertThat(ps.getMinAssignments()).isEqualTo(2);
            Assertions.assertThat(ps.getMaxAssignments()).isEqualTo(5);
        });
        Assertions.assertThat(max.getMemberStatus()).isEqualTo("Aktiv");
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
        existing.setDateOfBirth(LocalDate.of(1980, 4, 12));
        existing.setServices(List.of(kitchen));
        Participant gone = new Participant();
        gone.setEmail("gone@test.de");
        when(participantRepository.findFirstByEmailIgnoreCase("max@test.de")).thenReturn(Optional.of(existing));
        when(participantRepository.findByEmail("Max@Test.de")).thenReturn(Optional.of(existing));
        when(participantRepository.findAll()).thenReturn(List.of(existing, gone));

        ParticipantDiff diff = importing(member("max@test.de", LocalDate.of(1980, 4, 12), null, List.of()));

        // entry date and status are new; the services are the ones of the import (kitchen is added at import)
        Assertions.assertThat(diff.getUpdatedParticipants()).extracting(Participant::getEmail).containsExactly("Max@Test.de");
        Assertions.assertThat(diff.getChanges()).singleElement().satisfies(change -> {
            Assertions.assertThat(change.email()).isEqualTo("Max@Test.de");
            Assertions.assertThat(change.existing()).isSameAs(existing);
            Assertions.assertThat(change.fields()).containsExactly("mobileNumber", "memberSince", "memberStatus");
        });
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
        return new VFMember("1", "Max", "Powers", email, null, null, LocalDate.of(1980, 1, 1), null, null, status, List.of(), List.of(), List.of());
    }

    @Test
    void testEveryMemberIsImportedWithTheirStatus() {
        ParticipantDiff diff = importing(
                withStatus("a@test.de", "Aktiv"),
                withStatus("b@test.de", "aktiv  auf Probe"),
                withStatus("c@test.de", "Kombimitglied"),
                withStatus("d@test.de", "Passiv"),
                withStatus("e@test.de", " Passiv (fliegend) "),
                withStatus("f@test.de", "Fördernd"),
                withStatus("g@test.de", "Ehrenmitglied"),
                withStatus("h@test.de", null));

        Assertions.assertThat(diff.getSkippedMembers()).isEmpty();
        Assertions.assertThat(diff.getNewParticipants()).extracting(Participant::getEmail, Participant::getMemberStatus).containsExactly(
                Assertions.tuple("a@test.de", "Aktiv"), Assertions.tuple("b@test.de", "aktiv  auf Probe"),
                Assertions.tuple("c@test.de", "Kombimitglied"), Assertions.tuple("d@test.de", "Passiv"),
                Assertions.tuple("e@test.de", "Passiv (fliegend)"), Assertions.tuple("f@test.de", "Fördernd"),
                Assertions.tuple("g@test.de", "Ehrenmitglied"), Assertions.tuple("h@test.de", null));
    }

    @Test
    void testOnlyStatusesAddedToThePlansGetServices() {
        ParticipantDiff diff = importing(
                new VFMember("1", "A", "Aktiv", "a@test.de", null, null, LocalDate.of(1980, 1, 1), null, null, "aktiv", List.of(), List.of(), List.of("Windenfahrer")),
                new VFMember("2", "P", "Passiv", "p@test.de", null, null, LocalDate.of(1980, 1, 1), null, null, "Passiv", List.of(), List.of(), List.of()),
                new VFMember("3", "F", "Fördernd", "f@test.de", null, null, LocalDate.of(1980, 1, 1), null, null, "Fördernd", List.of(), List.of(), List.of("Windenfahrer")),
                new VFMember("4", "E", "Ehren", "e@test.de", null, null, LocalDate.of(1980, 1, 1), null, null, "Ehrenmitglied", List.of(), List.of(), List.of("Windenfahrer")),
                new VFMember("5", "N", "Ohne", "n@test.de", null, null, LocalDate.of(1980, 1, 1), null, null, null, List.of(), List.of(), List.of("Windenfahrer")));

        Assertions.assertThat(diff.getNewParticipants()).extracting(Participant::getEmail, Participant::getServices).containsExactly(
                Assertions.tuple("a@test.de", List.of(winch, kitchen)),
                Assertions.tuple("p@test.de", List.of(kitchen)),
                // not on the plans: neither the functions nor the services added at import
                Assertions.tuple("f@test.de", List.of()),
                Assertions.tuple("e@test.de", List.of()),
                Assertions.tuple("n@test.de", List.of()));
    }

    @Test
    void testMembersWhoLeftCanBeTakenOverOneByOne() {
        ParticipantDiff diff = importing(
                new VFMember("1", "Gerd", "Gönner", "gerd@test.de", null, null, LocalDate.of(1960, 1, 1), LocalDate.of(2001, 1, 1), LocalDate.of(2010, 1, 1), "Aktiv",
                        List.of(), List.of(), List.of("Windenfahrer")),
                new VFMember("2", "Fritz", "Förderer", "fritz@test.de", null, null, LocalDate.of(1960, 1, 1), null, LocalDate.of(2010, 1, 1), "Fördernd",
                        List.of(), List.of(), List.of("Windenfahrer")),
                member(null, LocalDate.of(1980, 1, 1), LocalDate.of(2000, 1, 1), List.of()),
                member("shared@test.de", LocalDate.of(1980, 1, 1), LocalDate.of(2000, 1, 1), List.of()),
                member("shared@test.de", LocalDate.of(1980, 1, 1), null, List.of()),
                member("nobirthday@test.de", null, null, List.of()));

        Assertions.assertThat(diff.getNewParticipants()).extracting(Participant::getEmail).containsExactly("shared@test.de");
        Assertions.assertThat(diff.getSkippedMembers()).extracting(ParticipantDiff.SkippedMember::reason)
                .containsExactly(SkipReason.LEFT, SkipReason.LEFT, SkipReason.LEFT, SkipReason.LEFT, SkipReason.NO_BIRTHDAY);
        Participant gerd = diff.getSkippedMembers().get(0).participant();
        Assertions.assertThat(gerd.getEmail()).isEqualTo("gerd@test.de");
        Assertions.assertThat(gerd.getMemberSince()).isEqualTo(LocalDate.of(2001, 1, 1));
        Assertions.assertThat(gerd.getMemberStatus()).isEqualTo("Aktiv");
        Assertions.assertThat(gerd.getServices()).containsExactly(winch, kitchen);
        // the status rule applies to them, too
        Assertions.assertThat(diff.getSkippedMembers().get(1).participant().getServices()).isEmpty();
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
