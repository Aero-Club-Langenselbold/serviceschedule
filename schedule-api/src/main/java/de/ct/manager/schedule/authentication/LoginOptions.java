package de.ct.manager.schedule.authentication;

import java.util.Set;

import de.ct.manager.schedule.tenant.ClubModule;

/**
 * How members sign in, readable without signing in: {@code vfLogin} = through Vereinsflieger (an API key is set), then
 * with the {@code securityQuestion} of the club ({@code null} for the local sign in). {@code modules}: what the
 * club uses, for the operations offered on a kiosk tablet; {@code null} without a club.
 */
public record LoginOptions(boolean vfLogin, String securityQuestion, Set<ClubModule> modules) {
}
