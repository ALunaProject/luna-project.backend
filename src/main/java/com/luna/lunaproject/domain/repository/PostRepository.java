package com.luna.lunaproject.domain.repository;

import com.luna.lunaproject.domain.entity.Post;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface PostRepository extends JpaRepository<Post, UUID> {

    void deleteByUserId(UUID userId);

    List<Post> findByUserId(UUID userId);   // import java.util.List

    @Query("select p from Post p join fetch p.user order by p.createdAt desc")
    List<Post> findAllWithUser();

}
