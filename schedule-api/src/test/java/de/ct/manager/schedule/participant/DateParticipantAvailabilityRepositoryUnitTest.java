package de.ct.manager.schedule.participant;

import java.time.LocalDate;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.EmbeddedDatabaseConnection;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;

import de.ct.manager.schedule.plan.Plan;
import de.ct.manager.schedule.plan.PlanRepository;

@DataJpaTest
@AutoConfigureTestDatabase(connection = EmbeddedDatabaseConnection.H2)
public class DateParticipantAvailabilityRepositoryUnitTest {
    @Autowired
    DateParticipantAvailabilityRepository dateParticipantAvailabilityRepository;

    @Autowired
    ParticipantRepository participantRepository;

    @Autowired
    PlanRepository planRepository;

    private Plan plan;
    private Participant participant;
    private LocalDate date = LocalDate.now();

    @BeforeEach
    void setup() {
        this.participant = new Participant();
        this.participant.setId("myparticipant");
        this.participant.setFirstname("John");
        this.participant.setLastname("Doe");
        this.participant.setEmail("testme@tryit.com");
        this.participant.setDateOfBirth(LocalDate.now());
        this.participant.setAvailabilityOverride(DefaultAvailability.AVAILABLE);
        this.participant = participantRepository.save(participant);

        this.plan = new Plan();
        this.plan.setId("fancyplan");
        this.plan.setDateFrom(LocalDate.now());
        this.plan.setDateUntil(LocalDate.now());
        this.plan.setName("Woah - what a plan");
        this.plan = planRepository.save(this.plan);

        DateParticipantAvailability dateParticipantAvailability = new DateParticipantAvailability();
        dateParticipantAvailability.setId("mydateparticipantavailability");
        dateParticipantAvailability.setPlan(this.plan);
        dateParticipantAvailability.setParticipant(this.participant);
        dateParticipantAvailability.setDate(this.date);
        dateParticipantAvailabilityRepository.save(dateParticipantAvailability);
    }

    @Test
    void findDateAvailability() {
        Assertions.assertThat(dateParticipantAvailabilityRepository.findById("mydateparticipantavailability")).isNotEmpty();
        Assertions.assertThat(dateParticipantAvailabilityRepository.findById("somethingstrange")).isEmpty();
    }

    @Test
    void addDateAvailability() {
        DateParticipantAvailability dateParticipantAvailability = new DateParticipantAvailability();
        dateParticipantAvailability.setId("wonderfulavailability");
        dateParticipantAvailability.setPlan(this.plan);
        dateParticipantAvailability.setParticipant(this.participant);
        dateParticipantAvailability.setDate(LocalDate.now());
        dateParticipantAvailabilityRepository.save(dateParticipantAvailability);

        Assertions.assertThat(dateParticipantAvailabilityRepository.findById("wonderfulavailability")).isNotEmpty();
    }

    @Test
    void findDateAvailabilityByPlan() {
        Assertions.assertThat(dateParticipantAvailabilityRepository.findByPlan(this.plan)).isNotEmpty();
    }

    @AfterEach
    void destroy() {
        dateParticipantAvailabilityRepository.deleteAll();
        participantRepository.deleteAll();
        planRepository.deleteAll();
    }
}
