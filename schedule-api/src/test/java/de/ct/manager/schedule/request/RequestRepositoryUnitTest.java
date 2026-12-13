package de.ct.manager.schedule.request;



import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.EmbeddedDatabaseConnection;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.data.domain.Sort;

import de.ct.manager.schedule.user.User;
import de.ct.manager.schedule.user.UserRepository;

@DataJpaTest
@AutoConfigureTestDatabase(connection = EmbeddedDatabaseConnection.H2)
class RequestRepositoryUnitTest {

    @Autowired
    RequestRepository requestRepository;

    @Autowired
    UserRepository userRepository;

    @BeforeEach
    void setup() {
        User author = new User("mail@superhero.com", "x");
        author.setId("test-user-id");
        author = userRepository.save(author);

        Request request = new Request();
        request.setId("reallyuniqueid");
        request.setHeadline("Anger Management");
        request.setDescription("What the world could look like if we all just got along.");
        request.setStatus(RequestStatus.OPEN);
        request.setType(RequestType.BUG);
        request.setAuthorUser(author);

        requestRepository.save(request);
    }

    @Test
    void findRequest() {
        Assertions.assertThat(requestRepository.findById("reallyuniqueid")).isNotEmpty();
        Assertions.assertThat(requestRepository.findById("somethingstrange")).isEmpty();
    }

    @Test
    void findAllByTheAccountOfTheAuthor() {
        Assertions.assertThat(requestRepository.findAllByAuthorUser_Id("somebody-else", Sort.by("id").descending())).isEmpty();
        Assertions.assertThat(requestRepository.findAllByAuthorUser_Id("test-user-id", Sort.by("id").descending())).hasSize(1);
    }

    @AfterEach
    void destroy() {
        requestRepository.deleteAll();
        userRepository.deleteAll();
    }
}
