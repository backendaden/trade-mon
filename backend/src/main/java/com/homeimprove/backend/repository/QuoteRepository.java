package com.homeimprove.backend.repository;

import com.homeimprove.backend.model.Quote;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Database access for quotes.
 *
 * {@code findForUpdate} locks a quote row (SELECT ... FOR UPDATE) so that
 * accepting, declining, editing or withdrawing it cannot race another request.
 * {@code findReference} reads only the quote's project id first, so the project
 * can be locked before the quote (always the same order, which prevents deadlocks).
 */
public interface QuoteRepository extends JpaRepository<Quote, Long> {
    // Read only the reference before locking; do not cache a stale Quote entity.
    interface Reference {
        Long getId();
        Long getProjectRequestId();
    }

    @Query("select q.id as id, q.projectRequestId as projectRequestId from Quote q where q.id = :id")
    Optional<Reference> findReference(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select q from Quote q where q.id = :id")
    Optional<Quote> findForUpdate(@Param("id") Long id);

    boolean existsByProjectRequestIdAndStatus(Long projectRequestId, String status);

    List<Quote> findByCustomerIdOrderByIdDesc(Long customerId);
    List<Quote> findByContractorIdOrderByIdDesc(Long contractorId);
    List<Quote> findByProjectRequestIdOrderByIdDesc(Long projectRequestId);
    List<Quote> findByProjectRequestIdAndContractorId(Long projectRequestId, Long contractorId);
}
