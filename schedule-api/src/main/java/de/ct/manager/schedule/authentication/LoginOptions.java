package de.ct.manager.schedule.authentication;

/**
 * How members sign in, readable without signing in: {@code vfLogin} = through Vereinsflieger (an API key is set), then
 * with the {@code securityQuestion} of the club ({@code null} for the local sign in).
 */
public record LoginOptions(boolean vfLogin, String securityQuestion) {
}
