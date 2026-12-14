package de.ct.manager.schedule.user;

import java.util.Collection;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import com.fasterxml.jackson.annotation.JsonIgnore;

import lombok.AllArgsConstructor;

@AllArgsConstructor
public class UserDetailsImpl implements UserDetails {
    private static final long serialVersionUID = 1L;

    /** Authority of sessions opened through the kiosk mode. */
    public static final String KIOSK = "KIOSK";

    private String id;
    private String username;

    @JsonIgnore
    private String password;

    private Collection<? extends GrantedAuthority> authorities;

    /** The account with its rights in a club; without membership ({@code null}) only the platform role is left. */
    public static UserDetailsImpl build(User user, TenantMembership membership) {
        return new UserDetailsImpl(
                user.getId(),
                user.getUsername(),
                user.getPassword(),
                authoritiesOf(user, membership));
    }

    /**
     * The same user signed in through the kiosk mode (name + PIN on a shared tablet): a plain member, rights and the
     * administrator role are ignored. {@link #KIOSK} marks the session, the security configuration limits it to the
     * maintenance and operations API.
     */
    public static UserDetailsImpl kiosk(UserDetailsImpl user) {
        return kiosk(user.getId(), user.getUsername(), user.getPassword());
    }

    public static UserDetailsImpl kiosk(User user) {
        return kiosk(user.getId(), user.getUsername(), user.getPassword());
    }

    private static UserDetailsImpl kiosk(String id, String username, String password) {
        return new UserDetailsImpl(id, username, password,
                List.of(new SimpleGrantedAuthority(UserRole.ROLE_USER.name()), new SimpleGrantedAuthority(KIOSK)));
    }

    /** The same session without {@link UserRole#ROLE_SUPER_ADMIN} (impersonation). */
    public static UserDetailsImpl withoutSuperAdmin(UserDetailsImpl user) {
        return new UserDetailsImpl(user.getId(), user.getUsername(), user.getPassword(), user.getAuthorities().stream()
                .filter(authority -> !UserRole.ROLE_SUPER_ADMIN.name().equals(authority.getAuthority()))
                .toList());
    }

    /** A super administrator working as the current club: its administrator, without the platform and whatever they are in the club themselves. */
    public static UserDetailsImpl clubWorker(UserDetailsImpl user) {
        return clubWorker(user.getId(), user.getUsername(), user.getPassword());
    }

    public static UserDetailsImpl clubWorker(User user) {
        return clubWorker(user.getId(), user.getUsername(), user.getPassword());
    }

    private static UserDetailsImpl clubWorker(String id, String username, String password) {
        return new UserDetailsImpl(id, username, password,
                List.of(new SimpleGrantedAuthority(UserRole.ROLE_USER.name()), new SimpleGrantedAuthority(UserRole.ROLE_ADMIN.name())));
    }

    /** A super administrator who is no member of the club: no rights in it, and no data of it either. */
    public boolean isPlatformOnly() {
        return !authorities.isEmpty() && authorities.stream().allMatch(authority -> UserRole.ROLE_SUPER_ADMIN.name().equals(authority.getAuthority()));
    }

    public boolean isKiosk() {
        return authorities.stream().anyMatch(authority -> KIOSK.equals(authority.getAuthority()));
    }

    private static List<GrantedAuthority> authoritiesOf(User user, TenantMembership membership) {
        Stream<String> platform = user.isSuperAdmin() ? Stream.of(UserRole.ROLE_SUPER_ADMIN.name()) : Stream.empty();
        Stream<String> club = membership == null || !membership.isActive() ? Stream.empty() : Stream.concat(
                membership.getRoles().stream().map(UserRole::name),
                membership.getPermissions().stream().map(UserPermission::name));
        return Stream.concat(club, platform)
                .map(SimpleGrantedAuthority::new)
                .collect(Collectors.toList());
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return authorities;
    }

    public String getId() {
        return id;
    }

    @Override
    public String getPassword() {
        return password;
    }

    @Override
    public String getUsername() {
        return username;
    }

    @Override
    public boolean isAccountNonExpired() {
        return true;
    }

    @Override
    public boolean isAccountNonLocked() {
        return true;
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return true;
    }

    @Override
    public boolean isEnabled() {
        return true;
    }
}
