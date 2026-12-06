package de.ct.manager.schedule.participant;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class MemberStatusServiceUnitTest {

    @Mock
    MemberStatusRepository repository;

    MemberStatusService service;

    private final MemberStatus active = new MemberStatus("Aktiv", true, true, 0);
    private final MemberStatus passive = new MemberStatus("Passiv", true, false, 1);
    private final MemberStatus supporting = new MemberStatus("Fördernd", false, false, 2);

    @BeforeEach
    void setUp() {
        service = new MemberStatusService(repository);
        when(repository.findAll()).thenReturn(List.of(active, passive, supporting));
        when(repository.findAllByOrderByPositionAscNameAsc()).thenReturn(List.of(active, passive, supporting));
        when(repository.countMembersByStatus()).thenReturn(new ArrayList<>(List.of(
                new Object[] { "Aktiv", 3L }, new Object[] { "aktiv ", 1L }, new Object[] { "Ehrenmitglied", 2L })));
    }

    private static Participant participant(String status, DefaultAvailability override) {
        Participant participant = new Participant();
        participant.setMemberStatus(status);
        participant.setAvailabilityOverride(override);
        return participant;
    }

    @Test
    void testTheRulesFollowTheConfiguredStatusIgnoringCaseAndSpaces() {
        MemberStatusService.Rules rules = service.rules();

        Assertions.assertThat(rules.addsToSchedule(" aktiv ")).isTrue();
        Assertions.assertThat(rules.addsToSchedule("PASSIV")).isTrue();
        Assertions.assertThat(rules.addsToSchedule("Fördernd")).isFalse();
        // unknown or no status: not on the plans, "I cannot"
        Assertions.assertThat(rules.addsToSchedule("Ehrenmitglied")).isFalse();
        Assertions.assertThat(rules.addsToSchedule(null)).isFalse();
        Assertions.assertThat(rules.statusDefault("Aktiv")).isEqualTo(DefaultAvailability.AVAILABLE);
        Assertions.assertThat(rules.statusDefault("Passiv")).isEqualTo(DefaultAvailability.UNAVAILABLE);
        Assertions.assertThat(rules.statusDefault("Ehrenmitglied")).isEqualTo(DefaultAvailability.UNAVAILABLE);
        Assertions.assertThat(rules.statusDefault(null)).isEqualTo(DefaultAvailability.UNAVAILABLE);
    }

    @Test
    void testTheOverrideOfAMemberWinsOverTheStatus() {
        MemberStatusService.Rules rules = service.rules();

        Assertions.assertThat(rules.defaultAvailability(participant("Aktiv", null))).isEqualTo(DefaultAvailability.AVAILABLE);
        Assertions.assertThat(rules.defaultAvailability(participant("Aktiv", DefaultAvailability.UNAVAILABLE))).isEqualTo(DefaultAvailability.UNAVAILABLE);
        Assertions.assertThat(rules.defaultAvailability(participant("Passiv", DefaultAvailability.AVAILABLE))).isEqualTo(DefaultAvailability.AVAILABLE);
        Assertions.assertThat(rules.defaultAvailability(participant(null, null))).isEqualTo(DefaultAvailability.UNAVAILABLE);

        Participant member = service.withDefaultAvailability(participant("Aktiv", null));
        Assertions.assertThat(member.getDefaultAvailability()).isEqualTo(DefaultAvailability.AVAILABLE);
    }

    @Test
    void testTheListShowsTheConfiguredStatusesThenTheOnesOnlyMembersHave() {
        List<MemberStatusResponse> list = service.list();

        Assertions.assertThat(list).extracting(MemberStatusResponse::name, MemberStatusResponse::configured, MemberStatusResponse::members)
                .containsExactly(
                        Assertions.tuple("Aktiv", true, 4L),
                        Assertions.tuple("Passiv", true, 0L),
                        Assertions.tuple("Fördernd", true, 0L),
                        Assertions.tuple("Ehrenmitglied", false, 2L));
        Assertions.assertThat(list.get(3).addToSchedule()).isFalse();
        Assertions.assertThat(list.get(3).defaultAvailable()).isFalse();
        Assertions.assertThat(list.get(3).id()).isNull();
    }

    @Test
    @SuppressWarnings("unchecked")
    void testSavingReplacesTheStatusesAndKeepsTheOnesWithTheSameName() {
        String activeId = active.getId();

        service.save(List.of(
                new MemberStatusRequest("  Ehren   mitglied ", false, true),
                new MemberStatusRequest("AKTIV", true, false)));

        ArgumentCaptor<List<MemberStatus>> removed = ArgumentCaptor.forClass(List.class);
        verify(repository).deleteAll(removed.capture());
        Assertions.assertThat(removed.getValue()).containsExactlyInAnyOrder(passive, supporting);
        ArgumentCaptor<MemberStatus> saved = ArgumentCaptor.forClass(MemberStatus.class);
        verify(repository, org.mockito.Mockito.times(2)).save(saved.capture());
        Assertions.assertThat(saved.getAllValues()).extracting(MemberStatus::getName, MemberStatus::isAddToSchedule, MemberStatus::isDefaultAvailable, MemberStatus::getPosition)
                .containsExactly(Assertions.tuple("Ehren mitglied", false, true, 0), Assertions.tuple("AKTIV", true, false, 1));
        // the same status (ignoring case) keeps its id
        Assertions.assertThat(saved.getAllValues().get(1).getId()).isEqualTo(activeId);
    }

    @Test
    void testInvalidOrDuplicateNamesAreRefused() {
        assertBadRequest(List.of(new MemberStatusRequest(" ", true, true)));
        assertBadRequest(List.of(new MemberStatusRequest("x".repeat(51), true, true)));
        assertBadRequest(List.of(new MemberStatusRequest("Aktiv", true, true), new MemberStatusRequest(" aktiv", false, false)));
        verify(repository, org.mockito.Mockito.never()).save(any());
    }

    private void assertBadRequest(List<MemberStatusRequest> requests) {
        Assertions.assertThatThrownBy(() -> service.save(requests))
                .isInstanceOfSatisfying(ResponseStatusException.class, e -> Assertions.assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST));
    }
}
