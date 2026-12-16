package de.ct.manager.schedule.event;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;

import de.ct.manager.schedule.event.VotingRights.Reason;
import de.ct.manager.schedule.event.VotingRights.Result;
import de.ct.manager.schedule.participant.Participant;

class VotingRightsUnitTest {

    private static final LocalDate DAY = LocalDate.of(2027, 2, 28);

    private static ClubEventSetting setting(int waitingMonths, Integer youthAge, YouthVote youthVote) {
        ClubEventSetting setting = new ClubEventSetting();
        setting.getVotingStatuses().addAll(Set.of("Aktiv", "Passiv (fliegend)"));
        setting.setWaitingMonths(waitingMonths);
        setting.setYouthAge(youthAge);
        setting.setYouthVote(youthVote);
        return setting;
    }

    private static Participant member(String status, String born, String since) {
        Participant member = new Participant();
        member.setMemberStatus(status);
        member.setDateOfBirth(LocalDate.parse(born));
        member.setMemberSince(since == null ? null : LocalDate.parse(since));
        return member;
    }

    private static Reason reason(ClubEventSetting setting, Participant member) {
        return new VotingRights(setting).of(member, DAY).reason();
    }

    @Test
    void testNobodyVotesBeforeTheClubChoosesStatuses() {
        Assertions.assertThat(reason(new ClubEventSetting(), member("Aktiv", "1980-01-01", "2000-01-01"))).isEqualTo(Reason.STATUS);
    }

    @Test
    void testTheStatusIsComparedIgnoringCaseAndSpaces() {
        ClubEventSetting setting = setting(0, null, YouthVote.JOINT);
        Assertions.assertThat(reason(setting, member(" passiv  (Fliegend)", "1980-01-01", null))).isEqualTo(Reason.ELIGIBLE);
        Assertions.assertThat(reason(setting, member("Fördernd", "1980-01-01", null))).isEqualTo(Reason.STATUS);
        Assertions.assertThat(reason(setting, member(null, "1980-01-01", null))).isEqualTo(Reason.STATUS);
    }

    @Test
    void testTheWaitingPeriodEndsOnItsDay() {
        VotingRights rights = new VotingRights(setting(6, null, YouthVote.JOINT));
        // joined on the last day of August: the last day of February
        Participant member = member("Aktiv", "1980-01-01", "2026-08-31");
        Assertions.assertThat(rights.of(member, DAY.minusDays(1))).isEqualTo(new Result(Reason.WAITING, DAY));
        Assertions.assertThat(rights.of(member, DAY).eligible()).isTrue();
        Assertions.assertThat(rights.of(member("Aktiv", "1980-01-01", null), DAY).reason()).isEqualTo(Reason.NO_ENTRY_DATE);
        // the entry date only matters with a waiting period
        Assertions.assertThat(reason(setting(0, null, YouthVote.JOINT), member("Aktiv", "1980-01-01", null))).isEqualTo(Reason.ELIGIBLE);
    }

    @Test
    void testTheYouthEndsOnTheBirthday() {
        ClubEventSetting setting = setting(0, 18, YouthVote.JOINT);
        Assertions.assertThat(reason(setting, member("Aktiv", "2009-02-28", null))).isEqualTo(Reason.ELIGIBLE);
        Assertions.assertThat(reason(setting, member("Aktiv", "2009-03-01", null))).isEqualTo(Reason.YOUTH);
        Assertions.assertThat(reason(setting(0, null, YouthVote.JOINT), member("Aktiv", "2015-01-01", null))).isEqualTo(Reason.ELIGIBLE);
    }

    @Test
    void testTheYouthCountsAsOneVoteInTheQuorum() {
        List<Participant> adults = List.of(member("Aktiv", "1980-01-01", null), member("Aktiv", "1981-01-01", null), member("Fördernd", "1980-01-01", null));
        List<Participant> all = List.of(adults.get(0), adults.get(1), adults.get(2), member("Aktiv", "2012-01-01", null), member("Aktiv", "2013-01-01", null));
        Assertions.assertThat(new VotingRights(setting(0, 18, YouthVote.JOINT)).votes(all, DAY)).isEqualTo(3);
        Assertions.assertThat(new VotingRights(setting(0, 18, YouthVote.NONE)).votes(all, DAY)).isEqualTo(2);
        Assertions.assertThat(new VotingRights(setting(0, 18, YouthVote.JOINT)).votes(adults, DAY)).as("no youth in the club").isEqualTo(2);
        Assertions.assertThat(new VotingRights(setting(0, null, YouthVote.JOINT)).votes(all, DAY)).isEqualTo(4);
    }

    @Test
    void testPercentagesAreRoundedUp() {
        ClubEvent event = new ClubEvent();
        Assertions.assertThat(EventService.quorum(event, 41)).isNull();
        event.setQuorumType(QuorumType.PERCENT);
        event.setQuorumValue(25);
        Assertions.assertThat(EventService.quorum(event, 41)).isEqualTo(11);
        Assertions.assertThat(EventService.quorum(event, 40)).isEqualTo(10);
        event.setQuorumType(QuorumType.COUNT);
        Assertions.assertThat(EventService.quorum(event, 3)).isEqualTo(25);
    }
}
