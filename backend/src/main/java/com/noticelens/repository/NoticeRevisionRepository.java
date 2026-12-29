package com.noticelens.repository;

import com.noticelens.entity.NoticeRevision;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface NoticeRevisionRepository extends JpaRepository<NoticeRevision, Long> {
    Optional<NoticeRevision> findByOldDeadlineId(Long oldDeadlineId);
    Optional<NoticeRevision> findByNewDeadlineId(Long newDeadlineId);
}