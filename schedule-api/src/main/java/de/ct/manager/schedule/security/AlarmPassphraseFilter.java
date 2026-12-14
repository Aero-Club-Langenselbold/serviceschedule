package de.ct.manager.schedule.security;

import java.io.IOException;
import java.util.List;

import org.springframework.http.HttpMethod;
import org.springframework.lang.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import de.ct.manager.schedule.settings.CommonSettingsRepository;
import de.ct.manager.schedule.settings.SettingConstants;
import de.ct.manager.schedule.tenant.TenantContext;
import de.ct.manager.schedule.tenant.Tenants;
import de.ct.manager.schedule.user.UserPermission;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public class AlarmPassphraseFilter extends OncePerRequestFilter {

    private static final String ALARM_MODULE = "ALARM";
    static final String PASSPHRASE_HEADER = "X-Alarm-Passphrase";
    private static final String ALARM_SAVE_PATH = "/alarm/save";
    private static final String ALARM_DEVICE_SAVE_PATH = "/alarm/status/save";

    private final CommonSettingsRepository commonSettingsRepository;
    private final Tenants tenants;

    public AlarmPassphraseFilter(CommonSettingsRepository commonSettingsRepository, Tenants tenants) {
        this.commonSettingsRepository = commonSettingsRepository;
        this.tenants = tenants;
    }

    @Override
    protected boolean shouldNotFilter(@NonNull HttpServletRequest request) {
        String path = request.getServletPath();
        return !(HttpMethod.POST.matches(request.getMethod())
                && (ALARM_SAVE_PATH.equals(path) || ALARM_DEVICE_SAVE_PATH.equals(path)));
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response,
            @NonNull FilterChain filterChain) throws ServletException, IOException {

        String providedPassphrase = request.getHeader(PASSPHRASE_HEADER);

        String tenantId = StringUtils.hasText(providedPassphrase) && SecurityContextHolder.getContext().getAuthentication() == null
                ? clubOf(providedPassphrase) : null;
        if (tenantId == null) {
            filterChain.doFilter(request, response);
            return;
        }
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken("alarm-passphrase", null,
                List.of(new SimpleGrantedAuthority(UserPermission.PERMISSION_ALARM_MANAGE.name()))));
        try (var club = TenantContext.enter(tenantId)) {
            filterChain.doFilter(request, response);
        }
    }

    /**
     * The device only sends its passphrase, so that also tells the club, among the ones with the alarm module. If two
     * clubs have the same one it opens neither: the event could end up with the wrong club.
     */
    private String clubOf(String passphrase) {
        List<String> matching = tenants.activeIdsWithModule(ALARM_MODULE).stream().filter(tenantId -> {
            try (var club = TenantContext.enter(tenantId)) {
                return commonSettingsRepository.findSettingByKey(SettingConstants.ALARM_PASSWORD)
                        .filter(setting -> passphrase.equals(setting.getSettingValue()))
                        .isPresent();
            }
        }).toList();
        if (matching.size() > 1) {
            log.error("The alarm passphrase is the one of {} clubs, the event is refused", matching.size());
        }
        return matching.size() == 1 ? matching.getFirst() : null;
    }
}
