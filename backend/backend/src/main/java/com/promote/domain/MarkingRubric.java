package com.promote.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.time.*;

@Entity @Table(name = "marking_rubrics")
@Getter @Setter
public class MarkingRubric extends Timestamps {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "question_id", nullable = false) private Long questionId;
    @Column(columnDefinition = "TEXT") private String criteria;   // JSON array: [{"name":..., "marks":...}]
    @Column(name = "partial_credit", columnDefinition = "TEXT") private String partialCredit;   // JSON object
}
