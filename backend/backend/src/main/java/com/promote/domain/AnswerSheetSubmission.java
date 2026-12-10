package com.promote.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.time.*;

@Entity @Table(name = "answer_sheet_submissions")
@Getter @Setter
public class AnswerSheetSubmission extends Timestamps {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "exam_id", nullable = false) private Long examId;
    @Column(name = "student_id", nullable = false) private Long studentId;
    @Column(nullable = false) private int attempt = 1;
    @Column(name = "original_name", nullable = false) private String originalName;
    @Column(name = "stored_path", nullable = false) private String storedPath;   // internal storage key, never shown to clients
    @Column(nullable = false) private String sha256;
    @Column(nullable = false) private String mime;
    @Column(nullable = false) private String status = "uploaded";
    @Column(columnDefinition = "TEXT") private String error;
    @Column(name = "uploaded_by", nullable = false) private Long uploadedBy;
    @Column(name = "size_bytes", nullable = false) private long sizeBytes;
    @Column(name = "page_count") private Integer pageCount;
}
