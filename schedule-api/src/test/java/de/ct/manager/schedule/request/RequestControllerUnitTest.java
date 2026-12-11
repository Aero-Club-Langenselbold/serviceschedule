package de.ct.manager.schedule.request;

import static org.hamcrest.Matchers.is;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultHandlers.print;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import de.ct.manager.schedule.achievement.AchievementService;
import de.ct.manager.schedule.notification.NotificationService;
import de.ct.manager.schedule.user.UserRole;
import de.ct.manager.schedule.util.AbstractControllerUnitTest;

@WebMvcTest(RequestController.class)
@Import({
    RequestService.class
})
public class RequestControllerUnitTest extends AbstractControllerUnitTest {

    @MockitoBean
    private RequestRepository requestRepository;

    @MockitoBean
    private AchievementService achievementService;

    @MockitoBean
    private NotificationService notificationService;

    @Test
    void testListRequests() throws Exception {
        mockValidAuthentication(UserRole.ROLE_SUPER_ADMIN);

        when(requestRepository.findAll(Sort.by("createdAt").descending())).thenReturn(generateListResponse());

        mockMvc.perform(
            get("/request/list")
                .contentType(MediaType.APPLICATION_JSON)
                .header("Authorization", "Bearer " + generateValidJwtToken(UserRole.ROLE_SUPER_ADMIN))
            )
            .andDo(print())
            .andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$[0].headline", is("Anger Management 0")));
    }

    @Test
    void testListUserRequests() throws Exception {
        mockValidAuthentication(UserRole.ROLE_USER);

        when(requestRepository.findAllByAuthor_EmailIgnoreCase("test@test.com", Sort.by("createdAt").descending())).thenReturn(generateListResponse());

        mockMvc.perform(
            get("/request/list")
                .contentType(MediaType.APPLICATION_JSON)
                .header("Authorization", "Bearer " + generateValidJwtToken(UserRole.ROLE_USER))
            )
            .andDo(print())
            .andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$[0].headline", is("Anger Management 0")));
    }

    @Test
    void testPageRequests() throws Exception {
        mockValidAuthentication(UserRole.ROLE_SUPER_ADMIN);
        PageRequest pr = PageRequest.of(2, 10, Direction.DESC, "headline");

        when(requestRepository.findAll(pr)).thenReturn(generatePageResponse());

        mockMvc.perform(
            get("/request/page")
                .param("page", "2")
                .param("size", "10")
                .param("sort", "headline,desc")
                .contentType(MediaType.APPLICATION_JSON)
                .header("Authorization", "Bearer " + generateValidJwtToken(UserRole.ROLE_SUPER_ADMIN))
            )
            .andDo(print())
            .andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.size", is(10)))
            .andExpect(jsonPath("$.totalElements", is(100)))
            .andExpect(jsonPath("$.content[0].headline", is("Anger Management 0")));
    }

    @Test
    void testPageUserRequests() throws Exception {
        mockValidAuthentication(UserRole.ROLE_USER);
        PageRequest pr = PageRequest.of(2, 10, Direction.DESC, "headline");

        when(requestRepository.findAllByAuthor_EmailIgnoreCase("test@test.com", pr)).thenReturn(generatePageResponse());

        mockMvc.perform(
            get("/request/page")
                .param("page", "2")
                .param("size", "10")
                .param("sort", "headline,desc")
                .contentType(MediaType.APPLICATION_JSON)
                .header("Authorization", "Bearer " + generateValidJwtToken(UserRole.ROLE_USER))
            )
            .andDo(print())
            .andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.size", is(10)))
            .andExpect(jsonPath("$.totalElements", is(100)))
            .andExpect(jsonPath("$.content[0].headline", is("Anger Management 0")));
    }

    @Test
    void testRequest() throws Exception {
        mockValidAuthentication(UserRole.ROLE_SUPER_ADMIN);

        when(requestRepository.findById("4711")).thenReturn(Optional.of(generateRequest(0)));

        mockMvc.perform(
            get("/request/fetch/4711")
                .contentType(MediaType.APPLICATION_JSON)
                .header("Authorization", "Bearer " + generateValidJwtToken(UserRole.ROLE_SUPER_ADMIN))
            )
            .andDo(print())
            .andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.headline", is("Anger Management 0")));
    }

    @Test
    void testCreateRequest() throws Exception {
        mockValidAuthentication(UserRole.ROLE_ADMIN);

        Request request = generateRequest(0);

        when(requestRepository.save(org.mockito.ArgumentMatchers.any(Request.class))).thenAnswer(invocation -> invocation.getArgument(0));

        mockMvc.perform(
            post("/request/save")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request))
                .header("Authorization", "Bearer " + generateValidJwtToken(UserRole.ROLE_ADMIN))
            )
            .andDo(print())
            .andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.headline", is("Anger Management 0")));
    }

    @Test
    void testDeleteRequest() throws Exception {
        mockValidAuthentication(UserRole.ROLE_SUPER_ADMIN);
        Request request = generateRequest(0);
        when(requestRepository.findById("4711")).thenReturn(Optional.of(request));

        mockMvc.perform(
            delete("/request/delete/4711")
                .contentType(MediaType.APPLICATION_JSON)
                .header("Authorization", "Bearer " + generateValidJwtToken(UserRole.ROLE_SUPER_ADMIN))
            )
            .andDo(print())
            .andExpect(status().isOk());
        org.mockito.Mockito.verify(requestRepository).delete(request);
    }

    @Test
    void testAdministratorsCannotDeleteRequestsOfOthers() throws Exception {
        mockValidAuthentication(UserRole.ROLE_ADMIN);
        when(requestRepository.findById("4711")).thenReturn(Optional.of(generateRequest(0)));

        mockMvc.perform(
            delete("/request/delete/4711")
                .contentType(MediaType.APPLICATION_JSON)
                .header("Authorization", "Bearer " + generateValidJwtToken(UserRole.ROLE_ADMIN))
            )
            .andExpect(status().isNotFound());
    }

    private Page<Request> generatePageResponse() {
        return new PageImpl<>(generateListResponse(), PageRequest.of(2, 10, Direction.DESC, "name"), 100);
    }

    private List<Request> generateListResponse() {
        List<Request> requests = new ArrayList<>();

        for (int i = 0; i < 10; i++) {

            requests.add(generateRequest(i));
        }

        return requests;
    }

    private Request generateRequest(int index) {
        Request request = new Request();
        request.setHeadline("Anger Management " + index);
        request.setDescription("What the world could look like if we all just got along.");

        return request;
    }
}
