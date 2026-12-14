package de.ct.manager.schedule.user;

import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import de.ct.manager.schedule.participant.Participant;
import jakarta.validation.Validator;

/**
 * Users the club adds itself, before they signed in for the first time ({@link TenantMembership#isPending()}): every
 * member taken over by an import and the ones of the users page. Nothing here tells whether there already was an account
 * (of another club).
 */
@Service
public class MemberAccounts {

    private static final int USERNAME_LENGTH = 50;

    private final UserRepository userRepository;
    private final TenantMembershipRepository membershipRepository;
    private final MembershipService memberships;
    private final Validator validator;

    public MemberAccounts(UserRepository userRepository, TenantMembershipRepository membershipRepository, MembershipService memberships, Validator validator) {
        this.userRepository = userRepository;
        this.membershipRepository = membershipRepository;
        this.memberships = memberships;
        this.validator = validator;
    }

    /**
     * Makes the e-mail address a plain member of the club; empty if it is one already (ignoring case). An account of
     * another club is only found by the very same spelling: the users page would show the one of the account.
     */
    @Transactional
    public Optional<TenantMembership> add(String username, String name) {
        if (userRepository.existsMember(username)) {
            return Optional.empty();
        }
        User user = userRepository.findByUsername(username).orElseGet(() -> userRepository.save(new User(username, MembershipService.unusablePassword())));
        TenantMembership membership = memberships.join(user, name);
        membership.setPending(true);
        return Optional.of(membershipRepository.save(membership));
    }

    /** A user for every member who has none; members whose e-mail address cannot be a username are left out. */
    @Transactional
    public int addMissing(Collection<Participant> participants) {
        return (int) participants.stream().filter(participant -> isUsername(participant.getEmail()))
                .filter(participant -> add(participant.getEmail(), participant.getFullname()).isPresent()).count();
    }

    /** The e-mail addresses of the members {@link #addMissing} would add a user for. */
    @Transactional(readOnly = true)
    public List<String> missing(Collection<Participant> participants) {
        Set<String> users = userRepository.findAllMembers().stream().map(user -> key(user.getUsername())).collect(Collectors.toSet());
        return participants.stream().map(Participant::getEmail).filter(email -> isUsername(email) && !users.contains(key(email))).distinct().toList();
    }

    private static String key(String username) {
        return username.toLowerCase(Locale.ROOT);
    }

    private boolean isUsername(String email) {
        return email != null && email.length() <= USERNAME_LENGTH && validator.validateValue(User.class, "username", email).isEmpty();
    }
}
