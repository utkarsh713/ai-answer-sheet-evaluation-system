package com.promote.repo;

import com.promote.domain.FacultyAssignment;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface FacultyAssignmentRepository extends JpaRepository<FacultyAssignment, Long> {
    boolean existsByUserIdAndSubjectId(Long userId, Long subjectId);

    @Query("select a.subjectId from FacultyAssignment a where a.userId = :userId")
    List<Long> subjectIdsOf(@Param("userId") Long userId);

    List<FacultyAssignment> findByUserId(Long userId);
}
