package de.ct.manager.schedule.user;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Somebody to add to the club by e-mail address, see {@link UserService#addUser}. */
public record AddUserRequest(@NotBlank @Email @Size(max = 50) String username, boolean admin) {
}
