package com.homeimprove.backend.repository;

import com.homeimprove.backend.model.Rating;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface RatingRepository extends JpaRepository<Rating, Long> {
    List<Rating> findByContractorId(Long contractorId);
}