package com.homeimprove.backend.repository;

import com.homeimprove.backend.model.ProjectRequest;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ProjectRequestRepository extends JpaRepository<ProjectRequest, Long> {
    List<ProjectRequest> findByCustomerIdOrderByIdDesc(Long customerId);
    List<ProjectRequest> findByTradeAndStatusOrderByIdDesc(String trade, String status);
}
