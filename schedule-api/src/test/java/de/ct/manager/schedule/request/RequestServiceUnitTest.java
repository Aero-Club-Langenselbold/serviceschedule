package de.ct.manager.schedule.request;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.web.server.ResponseStatusException;

import de.ct.manager.schedule.notification.NotificationService;
import de.ct.manager.schedule.participant.Participant;
import de.ct.manager.schedule.participant.ParticipantRepository;
import de.ct.manager.schedule.tenant.TestTenant;
import de.ct.manager.schedule.tenant.Tenants;
import de.ct.manager.schedule.tenant.Tenants.ManagedTenant;
import de.ct.manager.schedule.tenant.Tenants.Status;
import de.ct.manager.schedule.tenant.Tenants.Tenant;
import de.ct.manager.schedule.user.User;
import de.ct.manager.schedule.user.UserDetailsImpl;
import de.ct.manager.schedule.user.UserRepository;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class RequestServiceUnitTest {

    @Mock
    RequestRepository requestRepository;

    @Mock
    ParticipantRepository participantRepository;

    @Mock
    NotificationService notificationService;

    @Mock
    UserRepository userRepository;

    @Mock
    Tenants tenants;

    @InjectMocks
    RequestService requestService;

    private static UserDetailsImpl user(String username, String... authorities) {
        return new UserDetailsImpl("id-" + username, username, "x",
                java.util.Arrays.stream(authorities).map(SimpleGrantedAuthority::new).toList());
    }

    private static final UserDetailsImpl OWNER = user("Anna@Club.de", "ROLE_USER");
    private static final UserDetailsImpl OTHER = user("ben@club.de", "ROLE_USER");
    private static final UserDetailsImpl CLUB_ADMIN = user("admin@club.de", "ROLE_ADMIN");
    private static final UserDetailsImpl SUPER_ADMIN = user("super@club.de", "ROLE_USER", "ROLE_SUPER_ADMIN");

    private static Request requestOfAnna(RequestStatus status) {
        User anna = new User();
        anna.setId(OWNER.getId());
        Request request = new Request();
        request.setId("r1");
        request.setHeadline("Bug");
        request.setDescription("broken");
        request.setStatus(status);
        request.setAuthorUser(anna);
        return request;
    }

    /** Only super administrators read the entries of several clubs, so only they see which one it was. */
    @Test
    void testTheNameOfTheClub() {
        Request request = requestOfAnna(RequestStatus.OPEN);
        request.setTenantId("t2");
        request.setClubName("sent by somebody");
        when(requestRepository.findById("r1")).thenReturn(Optional.of(request));
        ManagedTenant first = new ManagedTenant(new Tenant("t1", "a", "Club A", "A", null, false, false, 0), Status.ACTIVE, null);
        ManagedTenant second = new ManagedTenant(new Tenant("t2", "b", "Club B", "B", null, false, false, 0), Status.DISABLED, null);

        when(tenants.all()).thenReturn(List.of(second));
        Assertions.assertThat(requestService.getRequest("r1", SUPER_ADMIN).getClubName()).isNull();
        when(tenants.all()).thenReturn(List.of(first, second));
        Assertions.assertThat(requestService.getRequest("r1", SUPER_ADMIN).getClubName()).isEqualTo("Club B");
        Assertions.assertThat(requestService.getRequest("r1", OWNER).getClubName()).isNull();
    }

    private static void assertNotFound(org.assertj.core.api.ThrowableAssert.ThrowingCallable call) {
        Assertions.assertThatThrownBy(call).isInstanceOf(ResponseStatusException.class)
                .satisfies(e -> Assertions.assertThat(((ResponseStatusException) e).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
    }

    @Test
    void testOwnersAndSuperAdminsReadARequestEverybodyElseGets404() {
        when(requestRepository.findById("r1")).thenReturn(Optional.of(requestOfAnna(RequestStatus.OPEN)));

        Assertions.assertThat(requestService.getRequest("r1", OWNER).isEditable()).isTrue();
        Assertions.assertThat(requestService.getRequest("r1", SUPER_ADMIN).isEditable()).isTrue();
        assertNotFound(() -> requestService.getRequest("r1", OTHER));
        assertNotFound(() -> requestService.getRequest("r1", CLUB_ADMIN));
        assertNotFound(() -> requestService.getRequest("unknown", SUPER_ADMIN));
    }

    @Test
    void testListsShowSuperAdminsEverythingAndOthersTheirOwn() {
        Sort newestFirst = Sort.by("createdAt").descending();
        when(requestRepository.findAll(newestFirst)).thenReturn(List.of(requestOfAnna(RequestStatus.OPEN), new Request()));
        when(requestRepository.findAllByAuthorUser_Id(CLUB_ADMIN.getId(), newestFirst)).thenReturn(List.of());
        when(requestRepository.findAllByAuthorUser_Id(OWNER.getId(), PageRequest.of(0, 10)))
                .thenReturn(new PageImpl<>(List.of(requestOfAnna(RequestStatus.OPEN))));

        Assertions.assertThat(requestService.getRequests(SUPER_ADMIN)).hasSize(2).allMatch(Request::isEditable);
        Assertions.assertThat(requestService.getRequests(CLUB_ADMIN)).isEmpty();
        Assertions.assertThat(requestService.getRequestsByPage(PageRequest.of(0, 10), OWNER).getContent()).hasSize(1);
    }

    @Test
    void testANewRequestIsOpenBelongsToTheCallerAndTellsTheSuperAdmins() {
        Participant anna = new Participant();
        anna.setFirstname("Anna");
        anna.setLastname("Albers");
        User account = new User();
        account.setId(OWNER.getId());
        when(userRepository.findByUsername("Anna@Club.de")).thenReturn(Optional.of(account));
        when(participantRepository.findFirstByEmailIgnoreCase("Anna@Club.de")).thenReturn(Optional.of(anna));
        when(requestRepository.save(any(Request.class))).thenAnswer(invocation -> invocation.getArgument(0));
        Request sent = new Request();
        sent.setHeadline("New");
        sent.setStatus(RequestStatus.CLOSED);
        sent.setAuthorUser(new User());
        sent.setAuthorName("Somebody else");

        Request saved = requestService.createRequest(sent, OWNER);

        Assertions.assertThat(saved.getStatus()).isEqualTo(RequestStatus.OPEN);
        Assertions.assertThat(saved.getAuthorUser()).isSameAs(account);
        Assertions.assertThat(saved.getAuthorName()).isEqualTo("Albers, Anna");
        Assertions.assertThat(saved.getTenantId()).isEqualTo(TestTenant.ID);
        Assertions.assertThat(saved.isEditable()).isTrue();
        verify(notificationService).requestCreated(saved, account);
    }

    @Test
    void testSavingNeverChangesTheStatusNorRequestsOfOthers() {
        Request stored = requestOfAnna(RequestStatus.IN_PROGRESS);
        when(requestRepository.findById("r1")).thenReturn(Optional.of(stored));
        when(requestRepository.save(any(Request.class))).thenAnswer(invocation -> invocation.getArgument(0));
        Request sent = requestOfAnna(RequestStatus.CLOSED);
        sent.setHeadline("Changed");

        Request saved = requestService.updateRequest(sent, OWNER);

        Assertions.assertThat(saved.getHeadline()).isEqualTo("Changed");
        Assertions.assertThat(saved.getStatus()).isEqualTo(RequestStatus.IN_PROGRESS);
        verify(notificationService, never()).requestStatusChanged(any(), any(), any());
        assertNotFound(() -> requestService.updateRequest(sent, OTHER));
        assertNotFound(() -> requestService.updateRequest(sent, CLUB_ADMIN));
    }

    @Test
    void testStatusChangesTellTheAuthorOnlyWhenTheStatusChanges() {
        Request stored = requestOfAnna(RequestStatus.OPEN);
        when(requestRepository.findById("r1")).thenReturn(Optional.of(stored));

        requestService.changeStatus("r1", RequestStatus.OPEN, SUPER_ADMIN);
        verify(notificationService, never()).requestStatusChanged(any(), any(), any());

        Assertions.assertThat(requestService.changeStatus("r1", RequestStatus.REJECTED, SUPER_ADMIN).getStatus()).isEqualTo(RequestStatus.REJECTED);
        verify(notificationService).requestStatusChanged(stored, RequestStatus.REJECTED, null);
    }

    @Test
    void testOwnersAndSuperAdminsDelete() {
        Request stored = requestOfAnna(RequestStatus.OPEN);
        when(requestRepository.findById("r1")).thenReturn(Optional.of(stored));

        assertNotFound(() -> requestService.deleteRequest("r1", CLUB_ADMIN));
        verify(requestRepository, never()).delete(any(Request.class));

        requestService.deleteRequest("r1", OWNER);
        requestService.deleteRequest("r1", SUPER_ADMIN);
        verify(requestRepository, org.mockito.Mockito.times(2)).delete(stored);
    }
}
