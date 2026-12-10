package de.ct.manager.schedule.winch;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface WinchRopeRepository extends JpaRepository<WinchRope, String> {

    /** Every rope, the retired ones included. */
    List<WinchRope> findAllByOrderByPositionAscNameAsc();

    List<WinchRope> findAllByRetirementKeyOrderByPositionAscNameAsc(String retirementKey);

    /** The ropes in use, without the retired ones. */
    default List<WinchRope> findInUse() {
        return findAllByRetirementKeyOrderByPositionAscNameAsc(WinchRope.IN_USE);
    }
}
