package com.homeimprove.backend.repository;

import com.homeimprove.backend.model.ProjectRequest;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Database access for project requests. {@code findForUpdate} locks a project while a quote is
 * accepted on it or while it is edited or deleted; {@code findByTradeAndStatus...} is the
 * contractor's list of open projects in their trade.
 */
public interface ProjectRequestRepository extends JpaRepository<ProjectRequest, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from ProjectRequest p where p.id = :id")
    Optional<ProjectRequest> findForUpdate(@Param("id") Long id);

    List<ProjectRequest> findByCustomerIdOrderByIdDesc(Long customerId);
    List<ProjectRequest> findByTradeAndStatusOrderByIdDesc(String trade, String status);

    /** Sets only the rough materials list, so it never overwrites a concurrent project edit. */
    @org.springframework.transaction.annotation.Transactional
    @org.springframework.data.jpa.repository.Modifying
    @Query(value = "UPDATE project_requests SET rough_materials = :json WHERE id = :id", nativeQuery = true)
    int saveRoughMaterials(@Param("id") Long id, @Param("json") String json);
}
