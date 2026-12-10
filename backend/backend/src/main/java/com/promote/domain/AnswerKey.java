package com.promote.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.time.*;

@Entity @Table(name = "answer_keys")
@Getter @Setter
public class AnswerKey extends Timestamps {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "question_id", nullable = false) private Long questionId;
    @Column(name = "answer_text", nullable = false, columnDefinition = "TEXT") private String answerText;
    @Column(columnDefinition = "TEXT") private String variants;   // JSON array of strings
    @Column(columnDefinition = "TEXT") private String concepts;   // JSON array of strings
}
