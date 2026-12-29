package com.noticelens.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "student_categories")
public class StudentCategory {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 50)
    private String branch;

    @Column(nullable = false)
    private short semester;

    @Column(nullable = false, length = 100)
    private String category;

    protected StudentCategory() {}

    public StudentCategory(String branch, short semester, String category) {
        this.branch = branch;
        this.semester = semester;
        this.category = category;
    }

    public Long getId() { return id; }
    public String getBranch() { return branch; }
    public short getSemester() { return semester; }
    public String getCategory() { return category; }
}