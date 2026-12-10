package com.promote.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.time.*;

@Entity @Table(name = "exams")
@Getter @Setter
public class Exam extends Timestamps {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false) private String title;
    @Column(name = "session", nullable = false) private String session;
    @Column(name = "subject_id", nullable = false) private Long subjectId;
    @Column(name = "exam_date", nullable = false) private LocalDate examDate;
    @Column(name = "max_marks", nullable = false) private double maxMarks;
    @Column(name = "duration_minutes", nullable = false) private int durationMinutes;
    @Column(nullable = false) private String status = "draft";   // draft | scheduled | archived
    @Column(name = "question_paper_path") private String questionPaperPath;
    @Column(name = "question_paper_original_name") private String questionPaperOriginalName;
    @Column(name = "created_by", nullable = false) private Long createdBy;
    @Version private Long version;   // optimistic locking: concurrent edits fail with 409 instead of overwriting
}
