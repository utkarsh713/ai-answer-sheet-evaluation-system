package com.promote.repo;

import com.promote.domain.Exam;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ExamRepository extends JpaRepository<Exam, Long>, JpaSpecificationExecutor<Exam> {
    @Query("select e.id from Exam e where e.status <> 'archived'")
    List<Long> activeIds();

    @Query("select e.id from Exam e where e.status <> 'archived' and e.subjectId in :subjectIds")
    List<Long> activeIdsForSubjects(@Param("subjectIds") Collection<Long> subjectIds);
}
