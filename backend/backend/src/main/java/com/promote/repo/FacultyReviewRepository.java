package com.promote.repo;

import com.promote.domain.FacultyReview;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FacultyReviewRepository extends JpaRepository<FacultyReview, Long> {
    List<FacultyReview> findByEvaluationIdOrderByIdDesc(Long evaluationId);

    Optional<FacultyReview> findFirstByEvaluationIdOrderByIdDesc(Long evaluationId);

    List<FacultyReview> findByReviewerIdOrderByIdDesc(Long reviewerId);
}
