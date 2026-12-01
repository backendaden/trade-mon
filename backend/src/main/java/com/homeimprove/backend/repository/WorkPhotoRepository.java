package com.homeimprove.backend.repository;

import com.homeimprove.backend.model.WorkPhoto;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * Database access for contractor work photos. Only the stored file name and type live in the
 * table; the image itself is on disk (see WorkPhotoService).
 */
public interface WorkPhotoRepository extends JpaRepository<WorkPhoto, Long> {
    List<WorkPhoto> findByContractorIdOrderByIdAsc(Long contractorId);
}
