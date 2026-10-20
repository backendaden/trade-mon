package com.homeimprove.backend.repository;

import com.homeimprove.backend.model.Quote;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface QuoteRepository extends JpaRepository<Quote, Long> {
    List<Quote> findByCustomerIdOrderByIdDesc(Long customerId);
    List<Quote> findByContractorIdOrderByIdDesc(Long contractorId);
    List<Quote> findByProjectRequestIdOrderByIdDesc(Long projectRequestId);
    List<Quote> findByProjectRequestIdAndContractorId(Long projectRequestId, Long contractorId);
}
