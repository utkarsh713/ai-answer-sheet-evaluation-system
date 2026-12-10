package com.promote.repo;

import com.promote.domain.MarkingRubric;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MarkingRubricRepository extends JpaRepository<MarkingRubric, Long> {
    Optional<MarkingRubric> findByQuestionId(Long questionId);
}
