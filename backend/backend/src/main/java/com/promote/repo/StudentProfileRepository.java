package com.promote.repo;

import com.promote.domain.StudentProfile;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StudentProfileRepository extends JpaRepository<StudentProfile, Long> {
    Optional<StudentProfile> findByEnrollmentNo(String enrollmentNo);
    boolean existsByEnrollmentNo(String enrollmentNo);
    Optional<StudentProfile> findByUserId(Long userId);
}
