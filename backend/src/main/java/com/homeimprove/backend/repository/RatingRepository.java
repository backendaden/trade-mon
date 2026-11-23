package com.homeimprove.backend.repository;

import com.homeimprove.backend.model.Rating;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface RatingRepository extends JpaRepository<Rating, Long> {
    // Lock an existing parent even when this customer's first rating does not exist yet.
    @Query(value = "SELECT id FROM users WHERE id = :id FOR UPDATE", nativeQuery = true)
    Long lockCustomer(@Param("id") Long id);

    List<Rating> findByContractorId(Long contractorId);

    /** A customer's latest rating of one contractor, so a second rating replaces it instead of piling up. */
    Optional<Rating> findFirstByContractorIdAndCustomerIdOrderByIdDesc(Long contractorId, Long customerId);
}
