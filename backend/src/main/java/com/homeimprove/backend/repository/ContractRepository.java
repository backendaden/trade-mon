package com.homeimprove.backend.repository;

import com.homeimprove.backend.model.Contract;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ContractRepository extends JpaRepository<Contract, Long> {
    List<Contract> findByContractorIdOrderByIdDesc(Long contractorId);
    List<Contract> findByCustomerIdOrderByIdDesc(Long customerId);
}
