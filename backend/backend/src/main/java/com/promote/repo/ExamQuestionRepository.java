package com.promote.repo;

import com.promote.domain.ExamQuestion;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ExamQuestionRepository extends JpaRepository<ExamQuestion, Long> {
    List<ExamQuestion> findByExamIdOrderById(Long examId);
    boolean existsByExamIdAndNumber(Long examId, String number);

    @Query("select coalesce(sum(q.maxMarks), 0) from ExamQuestion q where q.examId = :examId")
    double totalMarks(@Param("examId") Long examId);
}
