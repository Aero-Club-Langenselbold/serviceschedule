package de.ct.manager.schedule.event;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import de.ct.manager.schedule.event.EventDtos.EventSettings;
import de.ct.manager.schedule.event.EventDtos.EventSettingsRequest;
import de.ct.manager.schedule.event.EventDtos.VotingStatus;
import de.ct.manager.schedule.participant.MemberStatus;
import de.ct.manager.schedule.participant.MemberStatusService;
import de.ct.manager.schedule.participant.Participant;
import de.ct.manager.schedule.participant.ParticipantRepository;
import de.ct.manager.schedule.util.ClubClock;
import de.ct.manager.schedule.util.WebAddress;

/** The rules of the club for its events: who may vote, how long events are kept, where its privacy notice is. */
@Service
public class EventSettingsService {

    private final ClubEventSettingRepository repository;
    private final MemberStatusService memberStatuses;
    private final ParticipantRepository participants;
    private final ClubClock clock;

    public EventSettingsService(ClubEventSettingRepository repository, MemberStatusService memberStatuses, ParticipantRepository participants, ClubClock clock) {
        this.repository = repository;
        this.memberStatuses = memberStatuses;
        this.participants = participants;
        this.clock = clock;
    }

    /** The saved settings, else the defaults. */
    @Transactional(readOnly = true)
    public ClubEventSetting current() {
        return repository.findCurrent().orElseGet(ClubEventSetting::new);
    }

    @Transactional(readOnly = true)
    public EventSettings get() {
        ClubEventSetting setting = current();
        VotingRights rights = new VotingRights(setting);
        LocalDate today = clock.today();
        List<Participant> members = participants.findAll();
        return new EventSettings(statuses(setting), setting.getWaitingMonths(), setting.getYouthAge(), setting.getYouthVote(), setting.getRetentionDays(), setting.getActivityRetentionDays(),
                setting.getPrivacyUrl(), rights.votes(members, today), members.stream().filter(member -> rights.of(member, today).reason() == VotingRights.Reason.NO_ENTRY_DATE)
                        .map(Participant::getFullname).sorted(String.CASE_INSENSITIVE_ORDER).toList());
    }

    /** Every status of the member status settings and of members, and the voting ones nobody has any more. */
    private List<VotingStatus> statuses(ClubEventSetting setting) {
        Map<String, String> voting = new TreeMap<>();
        setting.getVotingStatuses().forEach(name -> voting.put(MemberStatus.key(name), name));
        List<VotingStatus> statuses = new ArrayList<>();
        memberStatuses.list().forEach(status -> statuses.add(new VotingStatus(status.name(), status.members(), voting.remove(MemberStatus.key(status.name())) != null)));
        voting.values().forEach(name -> statuses.add(new VotingStatus(name, 0, true)));
        return statuses;
    }

    @Transactional
    public EventSettings save(EventSettingsRequest request) {
        ClubEventSetting setting = current();
        setting.setWaitingMonths(request.waitingMonths());
        setting.setYouthAge(request.youthAge());
        setting.setYouthVote(request.youthVote());
        setting.setRetentionDays(request.retentionDays());
        setting.setActivityRetentionDays(request.activityRetentionDays());
        setting.setPrivacyUrl(WebAddress.check(request.privacyUrl()));
        // once each, ignoring case and spaces
        Set<String> names = Set.copyOf(request.votingStatuses().stream().collect(Collectors.toMap(MemberStatus::key, String::strip, (first, second) -> first)).values());
        setting.getVotingStatuses().retainAll(names);
        setting.getVotingStatuses().addAll(names);
        repository.saveAndFlush(setting);
        return get();
    }
}
