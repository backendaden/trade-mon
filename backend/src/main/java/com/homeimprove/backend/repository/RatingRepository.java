package com.homeimprove.backend.repository;

import com.homeimprove.backend.model.Rating;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

/**
 * Database access for ratings, plus the queries behind the "rate only after a completed job" rule.
 *
 * {@code LATEST_STATUS} is a job's newest status from job_status_updates.
 * {@code countCompletedJobs} and {@code findCompletedJobs} use it to find accepted
 * quotes whose latest status is "completed". {@code lockCustomer} serializes one
 * customer's rating changes so a rating can never be saved twice.
 */
public interface RatingRepository extends JpaRepository<Rating, Long> {
    // Lock an existing parent even when this customer's first rating does not exist yet.
    @Query(value = "SELECT id FROM users WHERE id = :id FOR UPDATE", nativeQuery = true)
    Long lockCustomer(@Param("id") Long id);

    List<Rating> findByContractorId(Long contractorId);

    /** The latest status of a job, 'scheduled' when nothing has been posted yet. */
    String LATEST_STATUS = "COALESCE((SELECT h.status FROM job_status_updates h WHERE h.quote_id = q.id ORDER BY h.id DESC LIMIT 1), 'scheduled')";

    /** How many of this customer's jobs with this contractor are finished (accepted quote, latest status completed). */
    @Query(value = "SELECT count(*) FROM quotes q WHERE q.customer_id = :customerId AND q.contractor_id = :contractorId "
            + "AND q.status = 'accepted' AND " + LATEST_STATUS + " = 'completed'", nativeQuery = true)
    long countCompletedJobs(@Param("customerId") Long customerId, @Param("contractorId") Long contractorId);

    /** One finished job a customer can rate. */
    interface CompletedJob {
        Long getQuoteId();
        String getJobTitle();
        Long getContractorId();
        String getContractorUsername();
        String getTrade();
    }

    @Query(value = "SELECT q.id AS \"quoteId\", q.job_title AS \"jobTitle\", q.contractor_id AS \"contractorId\", "
            + "u.username AS \"contractorUsername\", u.trade AS \"trade\" "
            + "FROM quotes q JOIN users u ON u.id = q.contractor_id "
            + "WHERE q.customer_id = :customerId AND q.status = 'accepted' AND " + LATEST_STATUS + " = 'completed' "
            + "ORDER BY q.id DESC", nativeQuery = true)
    List<CompletedJob> findCompletedJobs(@Param("customerId") Long customerId);

    List<Rating> findByCustomerIdOrderByIdDesc(Long customerId);

    List<Rating> findByContractorIdOrderByIdDesc(Long contractorId);

    /** A customer's latest rating of one contractor, so a second rating replaces it instead of piling up. */
    Optional<Rating> findFirstByContractorIdAndCustomerIdOrderByIdDesc(Long contractorId, Long customerId);
}
