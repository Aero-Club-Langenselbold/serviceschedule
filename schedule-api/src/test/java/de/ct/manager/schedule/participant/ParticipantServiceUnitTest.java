package de.ct.manager.schedule.participant;

import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.domain.Sort.Direction;
import org.springframework.mock.web.MockMultipartFile;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import de.ct.manager.schedule.plan.PlanEntryRepository;
import de.ct.manager.schedule.user.MembershipService;
import de.ct.manager.schedule.user.User;
import de.ct.manager.schedule.user.UserRepository;
import de.ct.manager.schedule.service.ServiceRepository;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT) // stubs shared between tests, as before under SpringExtension
class ParticipantServiceUnitTest {

    @Mock
    ParticipantRepository participantRepository;

    @Mock
    ServiceRepository serviceRepository;

    @Mock
    PlanEntryRepository planEntryRepository;

    @Mock
    UserRepository userRepository;

    @Mock
    MembershipService memberships;

    @Mock
    MemberStatusRepository memberStatusRepository;

    ParticipantService participantService;

    @BeforeEach
    void setUp() {
        participantService = new ParticipantService(participantRepository, serviceRepository, planEntryRepository,
                userRepository, memberships, new MemberStatusService(memberStatusRepository),
                new de.ct.manager.schedule.settings.SettingsService(org.mockito.Mockito.mock(de.ct.manager.schedule.settings.SettingsRepository.class), org.mockito.Mockito.mock(de.ct.manager.schedule.settings.CommonSettingsRepository.class),
                        org.mockito.Mockito.mock(de.ct.manager.schedule.tenant.ModuleAccess.class)),
                org.mockito.Mockito.mock(de.ct.manager.schedule.user.MemberAccounts.class));
    }

    @Test
    void testLoadParticipantsPage() {
        PageRequest pr = PageRequest.of(2, 10, Direction.DESC, "name");

        when(participantRepository.findMembers(pr, "", false, List.of(""), false)).thenReturn(generatePageResponse());

        Page<Participant> result = participantService.listParticipants(pr, null);

        Assertions.assertThat(result).isNotNull();
        Assertions.assertThat(result.getNumberOfElements()).isEqualTo(10);
        Assertions.assertThat(result.hasContent()).isTrue();
    }

    @Test
    void testLoadParticipantsList() {
        when(participantRepository.findAll(Sort.by("lastname").ascending().and(Sort.by("firstname").ascending()))).thenReturn(generateListResponse());

        List<Participant> result = participantService.listParticipants();

        Assertions.assertThat(result).isNotNull().hasSize(10);
    }

    @Test
    void testGetParticipant() {
        Participant participant = new Participant();
        participant.setFirstname("Donald");
        participant.setLastname("Duck");

        when(participantRepository.findById("1")).thenReturn(Optional.of(participant));
        when(participantRepository.findById("0")).thenReturn(Optional.empty());

        Assertions.assertThat(participantService.getParticipant("1")).isNotNull();
        Assertions.assertThatThrownBy(() -> participantService.getParticipant("0"))
            .isInstanceOf(org.springframework.web.server.ResponseStatusException.class)
            .hasMessageContaining("404");
    }

    @Test
    void testCreateOrUpdateParticipant() {
        Participant participant = new Participant();
        participant.setFirstname("Donald");
        participant.setLastname("Duck");

        when(participantRepository.save(participant)).thenReturn(participant);

        Assertions.assertThat(participantService.createOrUpdateParticipant(participant)).isNotNull();
    }

    @Test
    void testDeleteParticipant() {
        Participant participant = new Participant();
        participant.setFirstname("Donald");
        participant.setLastname("Duck");

        participant.setEmail("donald@duck.de");
        User user = new User("donald@duck.de", "x");

        when(participantRepository.findById("1")).thenReturn(Optional.of(participant));
        when(participantRepository.findById("0")).thenReturn(Optional.empty());
        when(userRepository.findByUsername("donald@duck.de")).thenReturn(Optional.of(user));

        participantService.deleteParticipant("1");
        Assertions.assertThatThrownBy(() -> participantService.deleteParticipant("0"))
            .isInstanceOf(org.springframework.web.server.ResponseStatusException.class)
            .hasMessageContaining("404");

        // plan entries keep the name, so does the linked user
        Mockito.verify(planEntryRepository).detachParticipant(participant, "Duck, Donald");
        Mockito.verify(memberships).rememberName(user, "Duck, Donald");
        Mockito.verify(participantRepository, Mockito.times(1)).delete(participant);
    }

    @Test
    void testImportParticipants() throws Exception {
        // Prepare a mock MultipartFile
        String csvContent = new String(
            Files.readAllBytes(Paths.get("src/test/resources/testimport.csv")),
            StandardCharsets.UTF_8
        );
        MockMultipartFile mockFile = new MockMultipartFile(
            "file",
            "testimport.csv",
            "text/csv",
            csvContent.getBytes()
        );

        // Mock the repository save behavior
        when(participantRepository.saveAll(Mockito.anyList())).thenAnswer(invocation -> invocation.getArgument(0));
        when(serviceRepository.findAll()).thenReturn(new ArrayList<>());

        // Call the service method
        participantService.importParticipants(mockFile);
    }

    private Page<Participant> generatePageResponse() {
        return new PageImpl<>(generateListResponse());
    }

    private List<Participant> generateListResponse() {
        List<Participant> participants = new ArrayList<>();

        for (int i = 0; i < 10; i++) {
            Participant participant = new Participant();
            participant.setFirstname("Donald");
            participant.setLastname("Duck No. " + i);
            participant.setEmail("donald.duck@angermanagementissues.com");
            participant.setDateOfBirth(LocalDate.now());
            participants.add(participant);
        }

        return participants;
    }
}
