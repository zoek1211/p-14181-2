package com.back.domain.post.post.repository;

import com.back.domain.post.post.entity.Post;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/**
 * 글(Post) 엔티티의 DB 접근을 담당하는 리포지토리(데이터 접근 계층).
 * <p>
 * 인터페이스만 선언하면 Spring Data JPA가 실행 시점에 구현체를 자동으로 만들어 빈으로 등록해준다.
 * JpaRepository&lt;엔티티 타입, ID 타입&gt;을 상속하는 것만으로 save, findById, findAll, delete, count, flush 등
 * 기본 CRUD 메서드를 공짜로 얻는다.
 * <p>
 * 댓글(PostComment)용 리포지토리는 따로 없다. 댓글은 Post(애그리거트 루트)를 통해 cascade로 저장/삭제되기 때문이다.
 */
public interface PostRepository extends JpaRepository<Post, Integer> {
    /**
     * id 내림차순으로 정렬했을 때 첫 번째 글, 즉 가장 최근에 생성된 글을 조회한다.
     * <p>
     * "쿼리 메서드": 메서드 이름 규칙(findFirst + By + OrderByIdDesc)만으로 Spring Data JPA가 JPQL을 자동 생성한다.
     * 대략 {@code select p from Post p order by p.id desc limit 1}과 같다.
     *
     * @return 가장 최근 글(글이 하나도 없으면 Optional.empty())
     */
    Optional<Post> findFirstByOrderByIdDesc();
}