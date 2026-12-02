package com.homeimprove.backend.repository;

import com.homeimprove.backend.model.WorkPhoto;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * Database access for contractor work photos. Only the stored file name and type live in the
 * table; the image itself is on disk (see WorkPhotoService).
 */
public interface WorkPhotoRepository extends JpaRepository<WorkPhoto, Long> {
    @org.springframework.data.jpa.repository.Query(value = "SELECT id FROM users WHERE id = :id FOR UPDATE", nativeQuery = true)
    Long lockOwner(@org.springframework.data.repository.query.Param("id") Long id);

    List<WorkPhoto> findByContractorIdOrderByIdAsc(Long contractorId);
}
