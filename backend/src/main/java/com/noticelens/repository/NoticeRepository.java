package com.noticelens.repository;

import com.noticelens.entity.Notice;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface NoticeRepository extends JpaRepository<Notice, Long> {
    Optional<Notice> findByNoticeRef(String noticeRef);
    Optional<Notice> findBySourceSha256(String sourceSha256);
}