package de.ct.manager.schedule.request;

import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RequestRepository extends JpaRepository<Request, String> {

    /** The requests this account wrote (the owner). */
    List<Request> findAllByAuthorUser_Id(String userId, Sort sort);

    Page<Request> findAllByAuthorUser_Id(String userId, Pageable pageable);
}
