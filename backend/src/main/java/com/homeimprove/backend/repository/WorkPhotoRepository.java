package com.homeimprove.backend.repository;

import com.homeimprove.backend.model.WorkPhoto;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface WorkPhotoRepository extends JpaRepository<WorkPhoto, Long> {
    List<WorkPhoto> findByContractorIdOrderByIdAsc(Long contractorId);
}
