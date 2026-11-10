package com.homeimprove.backend.repository;

import com.homeimprove.backend.model.Contract;
import org.springframework.data.jpa.repository.JpaRepository;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ContractRepository extends JpaRepository<Contract, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Contract c where c.id = :id")
    Optional<Contract> findForSigning(@Param("id") Long id);

    List<Contract> findByContractorIdOrderByIdDesc(Long contractorId);
    List<Contract> findByCustomerIdOrderByIdDesc(Long customerId);
}
