package com.promote.repo;

import com.promote.domain.PublishedResult;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PublishedResultRepository extends JpaRepository<PublishedResult, Long> {
    List<PublishedResult> findBySubmissionIdOrderByVersionDesc(Long submissionId);

    Optional<PublishedResult> findFirstBySubmissionIdOrderByVersionDesc(Long submissionId);

    long countBySubmissionId(Long submissionId);
}
