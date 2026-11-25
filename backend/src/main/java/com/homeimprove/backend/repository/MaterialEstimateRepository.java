package com.homeimprove.backend.repository;

import com.homeimprove.backend.model.MaterialEstimate;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface MaterialEstimateRepository extends JpaRepository<MaterialEstimate, Long> {
    @EntityGraph(attributePaths = "materials")
    java.util.Optional<MaterialEstimate> findFirstByProjectRequestIdAndContractorIdOrderByCreatedAtDescIdDesc(Long projectRequestId, Long contractorId);

    @EntityGraph(attributePaths = "materials")
    List<MaterialEstimate> findByContractorIdOrderByCreatedAtDescIdDesc(Long contractorId);

    @EntityGraph(attributePaths = "materials")
    @Query("""
            select e from MaterialEstimate e
            where e.projectRequestId in (select p.id from ProjectRequest p where p.customerId = :customerId)
            order by e.createdAt desc, e.id desc
            """)
    List<MaterialEstimate> findForProjectOwner(@Param("customerId") Long customerId);
}
