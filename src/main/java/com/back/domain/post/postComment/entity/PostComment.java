package com.back.domain.post.postComment.entity;

import com.back.domain.member.member.entity.Member;
import com.back.domain.post.post.entity.Post;
import com.back.global.exception.ServiceException;
import com.back.global.jpa.entity.BaseEntity;
import jakarta.persistence.Entity;
import jakarta.persistence.ManyToOne;
import lombok.Getter;
import lombok.NoArgsConstructor;

import static jakarta.persistence.FetchType.LAZY;

/**
 * 댓글(PostComment) 엔티티. DB의 post_comment 테이블 한 행에 대응한다.
 * <p>
 * [계층 역할] 엔티티 계층. 댓글 데이터와 "댓글 수정", "작성자만 수정/삭제 가능" 같은 규칙을 가진다.
 * <p>
 * 댓글은 독립적으로 존재하지 않고 항상 어떤 글(Post)에 속하므로, 생성/조회/삭제는 Post(애그리거트 루트)를
 * 통해서만 한다. 그래서 PostCommentRepository가 없고, 저장/삭제는 Post.comments의 cascade/orphanRemoval로 처리된다.
 */
@Entity
@Getter
// JPA가 DB 조회 결과로 객체를 만들 때 기본 생성자가 필요하다.
@NoArgsConstructor
public class PostComment extends BaseEntity {
    // 여러 댓글이 한 회원에게 속한다 → @ManyToOne (DB에는 author_id FK 컬럼).
    // 주의: fetch를 지정하지 않았으므로 @ManyToOne 기본값인 EAGER(즉시 로딩)로 동작한다.
    // → 댓글을 조회할 때마다 작성자(Member)도 무조건 같이 조회된다.
    // 실무 권장은 @ManyToOne(fetch = LAZY)다. 필요 없는 조회를 줄이고, 목록 조회 시 생기는 N+1 문제
    // (댓글 N개를 가져온 뒤 작성자를 N번 따로 조회)를 피하며, 실행될 SQL을 예측 가능하게 하기 위해서다.
    // 바로 아래 post 필드처럼 LAZY로 두고, 한 번에 필요할 때만 fetch join으로 가져오는 것이 일반적이다.
    // (강사님 코드에는 fetch = LAZY가 붙어 있지만 이 프로젝트에서는 생략되어 있다.)
    @ManyToOne
    private Member author;
    // 여러 댓글이 한 글에 속한다 → @ManyToOne. DB에는 post_id FK 컬럼으로 저장된다.
    // 이쪽이 외래키를 가지고 있으므로 양방향 관계의 "연관관계의 주인"이다(Post.comments의 mappedBy = "post"가 이 필드를 가리킴).
    // fetch = LAZY(지연 로딩): 댓글을 조회해도 글은 바로 조회하지 않고 프록시(가짜 객체)를 넣어둔다.
    // post.getTitle()처럼 실제 값이 필요해지는 순간에 SELECT 쿼리가 나간다.
    // (단, getId()는 프록시가 이미 id를 알고 있어서 보통 추가 쿼리 없이 바로 반환된다.)
    @ManyToOne(fetch = LAZY)
    private Post post;
    private String content;

    /**
     * 새 댓글을 만드는 생성자. 보통 직접 호출하지 않고 {@link Post#addComment(Member, String)}를 통해 만든다
     * (그래야 Post.comments 리스트에도 같이 추가되어 양방향 관계가 일치한다).
     *
     * @param author  댓글 작성자
     * @param post    댓글이 달릴 글
     * @param content 댓글 내용
     */
    public PostComment(Member author, Post post, String content) {
        this.author = author;
        this.post = post;
        this.content = content;
    }

    /**
     * 댓글 내용을 수정한다.
     * save() 호출 없이도 트랜잭션 커밋 시점에 더티 체킹(변경 감지)으로 UPDATE 쿼리가 자동 실행된다.
     *
     * @param content 새 내용
     */
    public void modify(String content) {
        this.content = content;
    }

    /**
     * 현재 요청자(actor)가 이 댓글을 수정할 수 있는지 검사한다(작성자 본인만 가능).
     * 실패 시 던진 예외는 GlobalExceptionHandler가 403 응답으로 바꿔준다.
     *
     * @param actor 현재 로그인한 회원
     * @throws ServiceException 403-1: 작성자가 아닌 경우
     */
    public void checkActorCanModify(Member actor) {
        // BaseEntity.equals는 id 비교로 재정의되어 있어서, 서로 다른 객체여도 id가 같으면 같은 회원으로 본다.
        if (!author.equals(actor))
            throw new ServiceException("403-1", "%d번 댓글 수정 권한이 없습니다.".formatted(getId()));
    }

    /**
     * 현재 요청자(actor)가 이 댓글을 삭제할 수 있는지 검사한다(작성자 본인만 가능).
     *
     * @param actor 현재 로그인한 회원
     * @throws ServiceException 403-2: 작성자가 아닌 경우
     */
    public void checkActorCanDelete(Member actor) {
        if (!author.equals(actor))
            throw new ServiceException("403-2", "%d번 댓글 삭제 권한이 없습니다.".formatted(getId()));
    }
}