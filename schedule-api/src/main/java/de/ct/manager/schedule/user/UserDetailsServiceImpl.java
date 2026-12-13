package de.ct.manager.schedule.user;

import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import jakarta.transaction.Transactional;
@Service
public class UserDetailsServiceImpl implements UserDetailsService {

    private final UserRepository userRepository;
    private final MembershipService memberships;

    public UserDetailsServiceImpl(UserRepository userRepository, MembershipService memberships) {
        this.userRepository = userRepository;
        this.memberships = memberships;
    }

    /** The account with its rights in the current club; only super administrators get in without being a member there. */
    @Override
    @Transactional
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new UsernameNotFoundException("User Not Found with username: " + username));

        TenantMembership membership = memberships.find(user).orElse(null);
        if (membership == null && !user.isSuperAdmin()) {
            throw new UsernameNotFoundException("User is no member of the club: " + username);
        }
        return UserDetailsImpl.build(user, membership);
    }
}
