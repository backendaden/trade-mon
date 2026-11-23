package com.homeimprove.backend.repository;

import com.homeimprove.backend.model.ProjectRequest;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProjectRequestRepository extends JpaRepository<ProjectRequest, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from ProjectRequest p where p.id = :id")
    Optional<ProjectRequest> findForUpdate(@Param("id") Long id);

    List<ProjectRequest> findByCustomerIdOrderByIdDesc(Long customerId);
    List<ProjectRequest> findByTradeAndStatusOrderByIdDesc(String trade, String status);
}
