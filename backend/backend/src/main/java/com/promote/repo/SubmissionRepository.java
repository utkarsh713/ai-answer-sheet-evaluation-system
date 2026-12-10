package com.promote.repo;

import com.promote.domain.AnswerSheetSubmission;
import java.util.Collection;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SubmissionRepository extends JpaRepository<AnswerSheetSubmission, Long> {
    boolean existsByExamIdAndStudentId(Long examId, Long studentId);
    boolean existsByExamIdAndSha256(Long examId, String sha256);
    Page<AnswerSheetSubmission> findByExamId(Long examId, Pageable pageable);
    long countByExamIdIn(Collection<Long> examIds);
    long countByExamIdInAndStatusIn(Collection<Long> examIds, Collection<String> statuses);
}
