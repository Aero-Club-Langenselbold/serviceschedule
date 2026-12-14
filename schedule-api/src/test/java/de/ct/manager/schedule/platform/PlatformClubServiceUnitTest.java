package de.ct.manager.schedule.platform;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import de.ct.manager.schedule.platform.PlatformClubService.Creation;
import de.ct.manager.schedule.platform.PlatformClubService.NewClub;
import de.ct.manager.schedule.security.JwtUtils.LoginMethod;
import de.ct.manager.schedule.tenant.Tenants;

class PlatformClubServiceUnitTest {

    /** The former version cannot be restored with a second club, so it takes a decision outside of the application. */
    @Test
    void testNoFurtherClubUntilTheInstallationIsReleasedForIt() {
        Tenants tenants = mock(Tenants.class);
        when(tenants.all()).thenReturn(List.of());
        PlatformClubService service = new PlatformClubService(tenants, null, null, null, null, null, null, null, null, null, null, null, false, 30);

        Assertions.assertThat(service.list(LoginMethod.ADMIN).creation()).isEqualTo(Creation.LOCKED);
        Assertions.assertThatThrownBy(() -> service.create(new NewClub("Club", "Club", "club"), "super@test.de", LoginMethod.ADMIN))
                .isInstanceOf(ResponseStatusException.class).hasMessageContaining("409");
        verify(tenants).all();
        org.mockito.Mockito.verifyNoMoreInteractions(tenants);
    }
}
