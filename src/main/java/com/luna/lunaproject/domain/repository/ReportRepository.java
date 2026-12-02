package com.luna.lunaproject.domain.repository;

import com.luna.lunaproject.domain.entity.Report;
import com.luna.lunaproject.domain.enums.CommentTargetType;
import com.luna.lunaproject.domain.enums.ReportTargetType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface ReportRepository extends JpaRepository<Report, UUID> {

    @EntityGraph(attributePaths = "author")
    List<Report> findAllByOrderByCreationDateDesc();

    void deleteByAuthorId(UUID authorId);

    void deleteByTargetTypeAndTargetId(ReportTargetType type, String targetId);
}