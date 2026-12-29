package com.noticelens.repository;

import com.noticelens.entity.Deadline;
import com.noticelens.entity.Notice;
import com.noticelens.entity.StudentCategory;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class DeadlineSpecification {
    private DeadlineSpecification() {}

    public static Specification<Deadline> matching(String branch, Short semester,
            String category, String keyword, LocalDate from, LocalDate to) {
        if (semester != null && (semester < 1 || semester > 8)) {
            throw new IllegalArgumentException("Semester must be between 1 and 8");
        }
        if (from != null && to != null && from.isAfter(to)) {
            throw new IllegalArgumentException("Invalid deadline range");
        }
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("status"), Deadline.Status.ACTIVE));
            if (hasText(branch) || semester != null || hasText(category)) {
                Join<Deadline, StudentCategory> audience = root.join("studentCategory");
                if (hasText(branch)) {
                    predicates.add(cb.equal(cb.lower(audience.<String>get("branch")), normalize(branch)));
                }
                if (semester != null) {
                    predicates.add(cb.equal(audience.get("semester"), semester));
                }
                if (hasText(category)) {
                    predicates.add(cb.equal(cb.lower(audience.<String>get("category")), normalize(category)));
                }
            }
            if (hasText(keyword)) {
                String pattern = "%" + normalize(keyword).replace("!", "!!")
                        .replace("%", "!%").replace("_", "!_") + "%";
                Join<Deadline, Notice> notice = root.join("notice");
                predicates.add(cb.or(
                        cb.like(cb.lower(root.<String>get("eventKey")), pattern, '!'),
                        cb.like(cb.lower(notice.<String>get("title")), pattern, '!'),
                        cb.like(cb.lower(notice.<String>get("extractedText")), pattern, '!')));
            }
            if (from != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.<LocalDate>get("deadlineDate"), from));
            }
            if (to != null) {
                predicates.add(cb.lessThanOrEqualTo(root.<LocalDate>get("deadlineDate"), to));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private static String normalize(String value) {
        return value.strip().toLowerCase(Locale.ROOT);
    }
}
