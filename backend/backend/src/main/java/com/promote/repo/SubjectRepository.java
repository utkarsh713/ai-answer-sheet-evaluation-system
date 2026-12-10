package com.promote.repo;

import com.promote.domain.Subject;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SubjectRepository extends JpaRepository<Subject, Long> {
    List<Subject> findByProgramIdOrderByCode(Long programId);
}
