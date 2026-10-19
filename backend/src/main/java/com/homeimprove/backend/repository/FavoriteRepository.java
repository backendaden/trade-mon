package com.homeimprove.backend.repository;

import com.homeimprove.backend.model.Favorite;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface FavoriteRepository extends JpaRepository<Favorite, Long> {
    List<Favorite> findByCustomerIdOrderByIdDesc(Long customerId);
    Optional<Favorite> findByCustomerIdAndContractorId(Long customerId, Long contractorId);
    boolean existsByCustomerIdAndContractorId(Long customerId, Long contractorId);
}
