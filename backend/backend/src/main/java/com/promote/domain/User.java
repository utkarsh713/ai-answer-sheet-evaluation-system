package com.promote.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.time.*;

@Entity @Table(name = "users")
@Getter @Setter
public class User extends Timestamps {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false) private String email;
    @Column(name = "password_hash", nullable = false) private String passwordHash;
    @Column(name = "full_name", nullable = false) private String fullName;
    @Column(nullable = false) private String role;   // "admin" | "faculty" | "student"
    @Column(name = "is_active", nullable = false) private boolean active = true;
}
