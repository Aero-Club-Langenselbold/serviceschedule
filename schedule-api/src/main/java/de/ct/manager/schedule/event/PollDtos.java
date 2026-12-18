package de.ct.manager.schedule.event;

import java.time.Instant;
import java.util.List;

import de.ct.manager.schedule.event.ClubEventPoll.AnswerType;
import de.ct.manager.schedule.event.ClubEventPoll.CloseReason;
import de.ct.manager.schedule.event.ClubEventPoll.Status;
import de.ct.manager.schedule.event.ClubEventPoll.Type;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Requests and responses of the polls. */
public final class PollDtos {

    private PollDtos() {
    }

    /**
     * {@code serverTime}: the devices count down with it, as their clocks may be wrong. {@code motions}: the motions of the
     * event, which the polls refer to; the same people see them.
     */
    public record PollList(Instant serverTime, List<PollView> polls, List<MotionView> motions) {
    }

    /** {@code file}: {@code null} without upload. {@code locked}: an opened poll decided on it, so it stays as it is. */
    public record MotionView(String id, int position, Integer version, String title, String description, String url, MotionFile file, List<Mover> movers, boolean locked) {
    }

    public record MotionFile(String name, String contentType, long size) {
    }

    /** {@code participantId}: {@code null} for a name only or a member deleted since. */
    public record Mover(String participantId, String name) {
    }

    /** {@code version}: the one loaded, not needed for a new motion. {@code url}: http(s), "www.…" gets https://. */
    public record MotionRequest(Integer version, @NotBlank @Size(max = ClubEventMotion.TITLE_LENGTH) String title,
            @Size(max = ClubEventMotion.DESCRIPTION_LENGTH) String description, @Size(max = ClubEventMotion.URL_LENGTH) String url,
            @NotNull @Size(max = MotionService.MAX_MOVERS) List<@NotNull @jakarta.validation.Valid MoverRequest> movers) {
    }

    /** A member ({@code participantId}) or else only a name. */
    public record MoverRequest(String participantId, @Size(max = MotionMover.NAME_LENGTH) String name) {
    }

    /**
     * {@code own} and {@code youth}: the votes of the viewer, {@code null} without one. {@code result} {@code null}: not known
     * yet. {@code management}: only for event administrators, drafts are too.
     */
    public record PollView(String id, int position, String question, String description, String motionId, Type type, AnswerType answerType, List<Option> options, int maxChoices,
            Integer durationSeconds, Status status, Instant openedAt, Instant closesAt, Instant closedAt, CloseReason closeReason,
            OwnVote own, OwnVote youth, Result result, PollManagement management) {
    }

    /** {@code label}: only for answers of the club itself. */
    public record Option(String id, PollOption.Kind kind, String label) {
    }

    /** Why somebody cannot vote in an open poll. */
    public enum Blocked {
        /** No right to vote, see the participation in the event. */
        NO_VOTE,
        /** § 34 BGB. */
        EXCLUDED,
        /** Entered by an event administrator when the poll was opened: votes by hand. */
        OUTSIDE,
        LEFT
    }

    /** {@code optionIds}: empty for anonymous polls, also after voting. {@code blocked} only while the poll is open. */
    public record OwnVote(Blocked blocked, boolean voted, List<String> optionIds) {
    }

    /**
     * {@code entitled}: the votes there were, {@code percentBase}: the ballots without abstentions, which the percentages refer
     * to. {@code externalBallots}: the ones outside of the application, {@code null} for anonymous polls and without any.
     */
    public record Result(int entitled, int ballots, int percentBase, Integer externalBallots, List<OptionResult> options, Instant establishedAt, Instant correctedAt) {
    }

    public record OptionResult(String optionId, int votes, Integer externalVotes) {
    }

    /**
     * {@code voted} of {@code entitled} in the application so far, only while the poll is open; {@code external}: the votes that
     * have to be cast outside of it. {@code exclusions}: ids of attendees. The quorum is the one on opening.
     */
    public record PollManagement(Integer version, List<String> exclusions, Integer voted, Integer entitled, Integer external, Integer quorumVotes, Integer quorumNeeded) {
    }

    /** {@code youth}: cast for the youth. */
    public record NamedVote(String name, boolean youth, List<String> optionIds) {
    }

    /**
     * {@code answers}, {@code abstention} and {@code maxChoices} only count for {@link AnswerType#CUSTOM}; yes and no always come with
     * an abstention. {@code version}: the one loaded, not needed for a new poll. {@code motionId}: the motion of the same event it
     * decides on, or {@code null}.
     */
    public record PollRequest(Integer version, @NotBlank @Size(max = ClubEventPoll.QUESTION_LENGTH) String question,
            @Size(max = ClubEventPoll.DESCRIPTION_LENGTH) String description, String motionId, @NotNull Type type, @NotNull AnswerType answerType,
            @Size(max = PollService.MAX_ANSWERS) List<@NotBlank @Size(max = PollOption.LABEL_LENGTH) String> answers, boolean abstention,
            @Min(1) @Max(PollService.MAX_ANSWERS) Integer maxChoices, @Min(ClubEventPoll.MIN_SECONDS) @Max(ClubEventPoll.MAX_SECONDS) Integer durationSeconds) {
    }

    /** All drafts of the event in their new order. */
    public record OrderRequest(@NotNull List<@NotNull String> pollIds) {
    }

    public record ExclusionsRequest(@NotNull List<@NotNull String> attendeeIds) {
    }

    public record ExtendRequest(@NotNull @Min(1) @Max(ClubEventPoll.MAX_SECONDS) Integer seconds) {
    }

    public record VoteRequest(@NotEmpty @Size(max = PollService.MAX_ANSWERS) List<@NotNull String> optionIds, boolean youth) {

        /** Spring logs request bodies when debugging: the choice never gets there. */
        @Override
        public String toString() {
            return "VoteRequest[withheld]";
        }
    }

    /** Ballots cast outside of the application and the votes of each answer on them. */
    public record ExternalVotesRequest(@NotNull @Min(0) Integer ballots, @NotNull List<@NotNull @jakarta.validation.Valid ExternalVotes> counts) {
    }

    public record ExternalVotes(@NotBlank String optionId, @NotNull @Min(0) Integer votes) {
    }
}
