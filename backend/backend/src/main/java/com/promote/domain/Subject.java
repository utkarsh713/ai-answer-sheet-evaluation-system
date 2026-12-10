package com.promote.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.time.*;

@Entity @Table(name = "subjects")
@Getter @Setter
public class Subject extends Timestamps {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "program_id", nullable = false) private Long programId;
    @Column(nullable = false) private int semester;
    @Column(nullable = false) private String code;
    @Column(nullable = false) private String name;
}
