package com.promote.domain;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(
    name = "published_results",
    uniqueConstraints = @UniqueConstraint(
        name = "uq_pr_submission_version",
        columnNames = {"submission_id", "version"}
    )
)
@Getter
@Setter
public class PublishedResult extends Timestamps {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "submission_id", nullable = false)
    private Long submissionId;

    @Column(nullable = false)
    private int version = 1;

    @Column(name = "total_marks", nullable = false)
    private double totalMarks;

    @Column(nullable = true, length = 5)
    private String grade;

    @Column(name = "published_by", nullable = false)
    private Long publishedBy;

    @Column(name = "published_at")
    private LocalDateTime publishedAt;
}
