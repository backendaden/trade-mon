package com.homeimprove.backend.repository;

import com.homeimprove.backend.model.Rating;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface RatingRepository extends JpaRepository<Rating, Long> {
    List<Rating> findByContractorId(Long contractorId);

    /** A customer's latest rating of one contractor, so a second rating replaces it instead of piling up. */
    Optional<Rating> findFirstByContractorIdAndCustomerIdOrderByIdDesc(Long contractorId, Long customerId);
}
