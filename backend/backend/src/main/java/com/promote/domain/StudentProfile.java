package com.promote.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.time.*;

@Entity @Table(name = "student_profiles")
@Getter @Setter
public class StudentProfile extends Timestamps {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "user_id", nullable = false) private Long userId;
    @Column(name = "enrollment_no", nullable = false) private String enrollmentNo;
    @Column(name = "program_id", nullable = false) private Long programId;
    @Column(nullable = false) private int semester;
}
