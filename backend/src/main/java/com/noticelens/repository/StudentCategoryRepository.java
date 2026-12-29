package com.noticelens.repository;

import com.noticelens.entity.StudentCategory;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface StudentCategoryRepository extends JpaRepository<StudentCategory, Long> {
    Optional<StudentCategory> findByBranchAndSemesterAndCategory(String branch, short semester, String category);
}