package com.back.domain.post.post.service;

import com.back.domain.member.member.entity.Member;
import com.back.domain.post.post.entity.Post;
import com.back.domain.post.post.repository.PostRepository;
import com.back.domain.post.postComment.entity.PostComment;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

/**
 * 글(Post)과 댓글(PostComment)에 대한 비즈니스 로직을 담당하는 서비스 계층.
 * <p>
 * [계층 구조] 컨트롤러(HTTP 요청/응답) → 서비스(업무 로직) → 리포지토리(DB 접근).
 * 컨트롤러가 리포지토리를 직접 쓰지 않고 서비스를 거치게 하면, 같은 로직을 여러 컨트롤러/테스트에서 재사용할 수 있다.
 * <p>
 * 실제 규칙(수정, 댓글 추가/삭제)은 엔티티(Post) 메서드에 들어 있어서 이 서비스는 대부분 위임만 하는 얇은 계층이다.
 * 댓글 관련 메서드도 여기 있는 이유: 댓글은 Post 애그리거트에 속하므로 별도 PostCommentService 없이 Post를 통해 다룬다.
 * <p>
 * [트랜잭션 참고] 이 클래스에는 @Transactional이 없고, 컨트롤러 메서드에 @Transactional이 붙어 있다.
 * 그래서 modify/writeComment/deleteComment처럼 엔티티 상태만 바꾸는 메서드도 컨트롤러 트랜잭션이 끝날 때
 * 더티 체킹/cascade로 DB에 반영된다. 실무에서는 보통 서비스 계층에 @Transactional을 두는 경우가 더 흔하다
 * (트랜잭션 경계 = 하나의 업무 단위이기 때문).
 */
@Service
// final 필드를 인자로 받는 생성자를 Lombok이 만들어준다 → 스프링이 생성자 주입으로 PostRepository를 넣어준다.
// 생성자 주입은 필드를 final로 둘 수 있고(불변), 테스트에서 직접 넣기도 쉬워서 실무 표준 방식이다.
@RequiredArgsConstructor
public class PostService {
    private final PostRepository postRepository;

    /**
     * 전체 글 개수를 조회한다.
     *
     * @return 글 개수
     */
    public long count() {
        return postRepository.count();
    }

    /**
     * 새 글을 작성(저장)한다.
     * <p>
     * 새로 만든(비영속) 엔티티는 save()를 해야 영속성 컨텍스트에 등록되고 INSERT 된다.
     * (이미 조회해온 엔티티의 "수정"과 달리, "생성"은 save가 필요하다.)
     * id 생성 전략이 IDENTITY라서 save() 시점에 바로 INSERT가 실행되고 id가 채워진다.
     *
     * @param author  작성자
     * @param title   제목
     * @param content 내용
     * @return id가 채워진 저장된 글
     */
    public Post write(Member author, String title, String content) {
        Post post = new Post(author, title, content);

        return postRepository.save(post);
    }

    /**
     * id로 글 하나를 조회한다.
     *
     * @param id 글 id
     * @return 찾은 글(없으면 Optional.empty()). 호출하는 쪽에서 없을 때의 처리를 강제하도록 Optional로 감싼다.
     */
    public Optional<Post> findById(int id) {
        return postRepository.findById(id);
    }

    /**
     * 모든 글을 조회한다.
     *
     * @return 글 목록
     */
    public List<Post> findAll() {
        return postRepository.findAll();
    }

    /**
     * 글을 수정한다. 엔티티 값만 바꾸면 트랜잭션 커밋 시 더티 체킹으로 UPDATE가 나가므로 save()를 호출하지 않는다.
     *
     * @param post    수정할 글(영속 상태여야 함)
     * @param title   새 제목
     * @param content 새 내용
     */
    public void modify(Post post, String title, String content) {
        post.modify(title, content);
    }

    /**
     * 글에 댓글을 작성한다. Post.comments의 cascade = PERSIST 덕분에 flush 시점에 댓글이 INSERT된다.
     *
     * @param author  댓글 작성자
     * @param post    댓글을 달 글
     * @param content 댓글 내용
     * @return 생성된 댓글(flush 전에는 id가 아직 0일 수 있음)
     */
    public PostComment writeComment(Member author, Post post, String content) {
        return post.addComment(author, content);
    }

    /**
     * 글에서 댓글을 삭제한다. 리스트에서 빠진 댓글은 orphanRemoval = true 때문에 DB에서도 삭제된다.
     *
     * @param post        댓글이 속한 글
     * @param postComment 삭제할 댓글
     * @return 삭제되었으면 true
     */
    public boolean deleteComment(Post post, PostComment postComment) {
        return post.deleteComment(postComment);
    }

    /**
     * 댓글 내용을 수정한다. 더티 체킹으로 반영되므로 save()가 필요 없다.
     *
     * @param postComment 수정할 댓글
     * @param content     새 내용
     */
    public void modifyComment(PostComment postComment, String content) {
        postComment.modify(content);
    }

    /**
     * 글을 삭제한다. Post.comments의 cascade = REMOVE 때문에 이 글의 댓글들도 함께 삭제된다.
     *
     * @param post 삭제할 글
     */
    public void delete(Post post) {
        postRepository.delete(post);
    }

    /**
     * 가장 최근에 작성된 글(id가 가장 큰 글)을 조회한다. 주로 테스트에서 "방금 만든 글" 확인용으로 쓰인다.
     *
     * @return 최근 글(없으면 Optional.empty())
     */
    public Optional<Post> findLatest() {
        return postRepository.findFirstByOrderByIdDesc();
    }

    /**
     * 영속성 컨텍스트에 쌓인 변경 내용(INSERT/UPDATE/DELETE)을 지금 즉시 DB에 SQL로 보낸다.
     * <p>
     * flush는 커밋이 아니다. 트랜잭션은 그대로 유지되고, 나중에 롤백되면 같이 취소된다.
     * cascade로 저장되는 댓글의 id를 응답 전에 얻어야 할 때처럼, 지금 당장 SQL 실행 결과가 필요할 때 쓴다.
     */
    public void flush() {
        postRepository.flush();
    }
}