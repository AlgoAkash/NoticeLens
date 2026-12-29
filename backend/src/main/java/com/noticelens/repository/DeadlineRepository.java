package com.noticelens.repository;

import com.noticelens.entity.Deadline;
import org.springframework.data.jpa.repository.JpaRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface DeadlineRepository extends JpaRepository<Deadline, Long> {
    List<Deadline> findByNoticeId(Long noticeId);
    List<Deadline> findByStudentCategoryIdAndStatusAndDeadlineDateGreaterThanEqualOrderByDeadlineDateAsc(Long studentCategoryId, Deadline.Status status, LocalDate date);
    Optional<Deadline> findByEventKeyAndStudentCategoryIdAndStatus(String eventKey, Long studentCategoryId, Deadline.Status status);
}