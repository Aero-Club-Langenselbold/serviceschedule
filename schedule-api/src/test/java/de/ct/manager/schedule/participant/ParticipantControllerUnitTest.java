package de.ct.manager.schedule.participant;

import static org.hamcrest.Matchers.is;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultHandlers.print;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.domain.Sort.Direction;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import de.ct.manager.schedule.plan.PlanEntryRepository;
import de.ct.manager.schedule.request.RequestRepository;
import de.ct.manager.schedule.service.ServiceRepository;
import de.ct.manager.schedule.user.UserRole;
import de.ct.manager.schedule.util.AbstractControllerUnitTest;

@WebMvcTest(ParticipantController.class)
@Import({
    ParticipantService.class,
    de.ct.manager.schedule.participant.MemberStatusService.class
})
class ParticipantControllerUnitTest extends AbstractControllerUnitTest {

    @MockitoBean
    private de.ct.manager.schedule.participant.MemberStatusRepository memberStatusRepository;

    @MockitoBean
    private ServiceRepository serviceRepository;

    @MockitoBean
    private de.ct.manager.schedule.settings.SettingsService settingsService;

    @MockitoBean
    private PlanEntryRepository planEntryRepository;

    @MockitoBean
    private RequestRepository requestRepository;

    @MockitoBean
    private de.ct.manager.schedule.plugins.vf.VFMemberImportService vfMemberImportService;

    @Test
    void testPageParticipants() throws Exception {
        mockValidAuthentication(UserRole.ROLE_ADMIN);
        PageRequest pr = PageRequest.of(2, 10, Direction.DESC, "name");

        when(participantRepository.findMembers(pr, "", false, List.of(""), false)).thenReturn(generatePageResponse());

        mockMvc.perform(
            get("/participant/page")
                .param("page", "2")
                .param("size", "10")
                .param("sort", "name,desc")
                .contentType(MediaType.APPLICATION_JSON)
                .header("Authorization", "Bearer " + generateValidJwtToken(UserRole.ROLE_ADMIN))
            )
            .andDo(print())
            .andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.size", is(10)))
            .andExpect(jsonPath("$.totalElements", is(100)))
            .andExpect(jsonPath("$.content[0].lastname", is("Duck No. 0")));
    }

    @Test
    void testListParticipants() throws Exception {
        mockValidAuthentication(UserRole.ROLE_ADMIN);
        when(participantRepository.findAll(Sort.by("lastname").ascending().and(Sort.by("firstname").ascending()))).thenReturn(generateListResponse());

        mockMvc.perform(
            get("/participant/list")
                .contentType(MediaType.APPLICATION_JSON)
                .header("Authorization", "Bearer " + generateValidJwtToken(UserRole.ROLE_ADMIN))
            )
            .andDo(print())
            .andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$[0].lastname", is("Duck No. 0")));
    }

    @Test
    void testParticipant() throws Exception {
        mockValidAuthentication(UserRole.ROLE_ADMIN);
        when(participantRepository.findById("4711")).thenReturn(Optional.of(generateParticipant(0)));

        mockMvc.perform(
            get("/participant/fetch/4711")
                .contentType(MediaType.APPLICATION_JSON)
                .header("Authorization", "Bearer " + generateValidJwtToken(UserRole.ROLE_ADMIN))
            )
            .andDo(print())
            .andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.firstname", is("Donald")))
            .andExpect(jsonPath("$.lastname", is("Duck No. 0")));
    }

    @Test
    void testCreateParticipant() throws Exception {
        mockValidAuthentication(UserRole.ROLE_ADMIN);
        Participant participant = generateParticipant(0);

        when(participantRepository.save(any())).thenReturn(participant);

        mockMvc.perform(
            post("/participant/save")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(participant))
                .header("Authorization", "Bearer " + generateValidJwtToken(UserRole.ROLE_ADMIN))
            )
            .andDo(print())
            .andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.firstname", is("Donald")))
            .andExpect(jsonPath("$.lastname", is("Duck No. 0")));
    }

    @Test
    void testDeleteParticipant() throws Exception {
        mockValidAuthentication(UserRole.ROLE_ADMIN);
        when(participantRepository.findById("4711")).thenReturn(Optional.of(generateParticipant(0)));

        mockMvc.perform(
            delete("/participant/delete/4711")
                .contentType(MediaType.APPLICATION_JSON)
                .header("Authorization", "Bearer " + generateValidJwtToken(UserRole.ROLE_ADMIN))
            )
            .andDo(print())
            .andExpect(status().isOk());
    }

    @Test
    void testImportParticipants() throws Exception {
        mockValidAuthentication(UserRole.ROLE_ADMIN);

        String csvContent = new String(
            Files.readAllBytes(Paths.get("src/test/resources/testimport.csv")),
            StandardCharsets.UTF_8
        );

        MockMultipartFile file = new MockMultipartFile(
            "file",
            "participants.csv",
            "text/csv",
            csvContent.getBytes()
        );

        mockMvc.perform(
            multipart("/participant/import")
                .file(file)
                .contentType(MediaType.MULTIPART_FORM_DATA)
                .header("Authorization", "Bearer " + generateValidJwtToken(UserRole.ROLE_ADMIN))
            )
            .andDo(print())
            .andExpect(status().isOk());
    }

    private Page<Participant> generatePageResponse() {
        return new PageImpl<>(generateListResponse(), PageRequest.of(2, 10, Direction.DESC, "name"), 100);
    }

    private List<Participant> generateListResponse() {
        List<Participant> participants = new ArrayList<>();

        for (int i = 0; i < 10; i++) {

            participants.add(generateParticipant(i));
        }

        return participants;
    }

    private Participant generateParticipant(int index) {
        Participant participant = new Participant();
        participant.setFirstname("Donald");
        participant.setLastname("Duck No. " + index);
        participant.setEmail("donald.duck@angermanagementissues.com");
        participant.setDateOfBirth(LocalDate.now());

        return participant;
    }
}
