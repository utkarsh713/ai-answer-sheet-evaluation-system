package com.promote.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "question_evaluations")
@Getter
@Setter
public class QuestionEvaluation extends Timestamps {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "job_id", nullable = false)
    private Long jobId;

    @Column(name = "submission_id", nullable = false)
    private Long submissionId;

    @Column(name = "question_id", nullable = false)
    private Long questionId;

    @Column(name = "suggested_marks", nullable = false)
    private double suggestedMarks;

    @Column(columnDefinition = "TEXT")
    private String feedback;

    @Column(name = "rubric_matches", columnDefinition = "TEXT")
    private String rubricMatches;

    @Column(name = "eval_confidence")
    private Double evalConfidence;

    @Column(name = "model_meta", columnDefinition = "TEXT")
    private String modelMeta;

    @Column(nullable = false)
    private String status = "pending_review";
}
