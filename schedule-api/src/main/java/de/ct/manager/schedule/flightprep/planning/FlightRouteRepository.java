package de.ct.manager.schedule.flightprep.planning;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import de.ct.manager.schedule.user.User;

public interface FlightRouteRepository extends JpaRepository<FlightRoute, String> {

    /** The own ones ({@code userId} of nobody: none) and the shared ones, the latest first. */
    @Query("SELECT r FROM FlightRoute r JOIN FETCH r.user WHERE r.shared = true OR r.user.id = :userId ORDER BY r.updatedAt DESC, r.id")
    List<FlightRoute> findVisible(String userId);

    long countByUser(User user);

    @Modifying
    @Query("DELETE FROM FlightRoute r WHERE r.user = :user AND r.shared = false")
    void deletePrivateOf(User user);
}
