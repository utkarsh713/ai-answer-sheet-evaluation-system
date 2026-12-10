package com.promote.repo;

import com.promote.domain.AnswerKey;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AnswerKeyRepository extends JpaRepository<AnswerKey, Long> {
    Optional<AnswerKey> findByQuestionId(Long questionId);
}
