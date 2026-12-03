package de.ct.manager.schedule.plugins.vf;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** The security question of the Vereinsflieger sign in and its answer. */
public record VFSecurityQuestionRequest(
        @NotBlank @Size(max = 200) String question,
        @NotBlank @Size(max = 100) String answer) {

    @Override
    public String toString() {
        // never log the answer
        return "VFSecurityQuestionRequest[question=" + question + "]";
    }
}
