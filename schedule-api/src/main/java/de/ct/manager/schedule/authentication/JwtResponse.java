package de.ct.manager.schedule.authentication;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;

import de.ct.manager.schedule.user.UserDetailsImpl;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class JwtResponse {
    private static final String PERMISSION_PREFIX = "PERMISSION_";

    private String token;
    private String type = "Bearer";
    private String id;
    private String username;
    private List<String> roles;
    private List<String> permissions;
    private String impersonator;
    // signed in through the kiosk mode: a plain member limited to maintenance and operations
    private boolean kiosk;
    // a super administrator working as this club, also while they work as one of its members
    private boolean asClub;
    // only instead of a session: the clubs to choose from when the account belongs to several
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private List<Choice> tenants;

    /** A club as it is shown to somebody signing in. */
    public record Choice(String id, String name, String shortName) {
    }

    /** No session yet: the sign in has to be repeated with one of the clubs. */
    public static JwtResponse choose(List<Choice> tenants) {
        JwtResponse response = new JwtResponse();
        response.setTenants(tenants);
        return response;
    }

    public static JwtResponse of(String token, UserDetailsImpl userDetails, String impersonator) {
        List<String> authorities = userDetails.getAuthorities().stream().map(item -> item.getAuthority())
                .filter(authority -> !UserDetailsImpl.KIOSK.equals(authority)).toList();

        return new JwtResponse(token, "Bearer",
                                userDetails.getId(),
                                userDetails.getUsername(),
                                authorities.stream().filter(authority -> !authority.startsWith(PERMISSION_PREFIX)).toList(),
                                authorities.stream().filter(authority -> authority.startsWith(PERMISSION_PREFIX)).toList(),
                                impersonator,
                                userDetails.isKiosk(),
                                false,
                                null);
    }

    public static JwtResponse ofClubWork(String token, UserDetailsImpl userDetails, String impersonator) {
        JwtResponse response = of(token, userDetails, impersonator);
        response.setAsClub(true);
        return response;
    }
}
