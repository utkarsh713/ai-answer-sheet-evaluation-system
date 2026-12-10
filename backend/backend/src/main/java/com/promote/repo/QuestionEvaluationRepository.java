package com.promote.repo;

import com.promote.domain.QuestionEvaluation;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface QuestionEvaluationRepository extends JpaRepository<QuestionEvaluation, Long> {
    List<QuestionEvaluation> findBySubmissionIdOrderByIdDesc(Long submissionId);

    List<QuestionEvaluation> findBySubmissionIdAndStatusOrderByIdDesc(
        Long submissionId, String status
    );

    long countBySubmissionIdAndStatus(Long submissionId, String status);
}
