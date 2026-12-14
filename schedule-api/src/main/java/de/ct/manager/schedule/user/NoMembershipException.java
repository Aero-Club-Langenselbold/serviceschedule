package de.ct.manager.schedule.user;

import org.springframework.security.core.userdetails.UsernameNotFoundException;

/** The account exists, but is no (longer a) member of the current club; a sign in does not tell it from an unknown account. */
public class NoMembershipException extends UsernameNotFoundException {

    private static final long serialVersionUID = 1L;

    public NoMembershipException(String username) {
        super("User is no member of the club: " + username);
    }
}
