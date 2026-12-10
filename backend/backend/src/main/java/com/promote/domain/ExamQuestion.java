package com.promote.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.time.*;

@Entity @Table(name = "exam_questions")
@Getter @Setter
public class ExamQuestion extends Timestamps {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "exam_id", nullable = false) private Long examId;
    @Column(name = "number", nullable = false) private String number;
    @Column(name = "text", nullable = false, columnDefinition = "TEXT") private String text;
    @Column(name = "max_marks", nullable = false) private double maxMarks;
    @Column(name = "answer_format", nullable = false) private String answerFormat = "descriptive";
    @Column(name = "negative_marks", nullable = false) private double negativeMarks = 0;
}
