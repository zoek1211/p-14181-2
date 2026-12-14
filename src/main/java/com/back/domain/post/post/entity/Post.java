package com.back.domain.post.post.entity;

import com.back.domain.member.member.entity.Member;
import com.back.domain.post.postComment.entity.PostComment;
import com.back.global.exception.ServiceException;
import com.back.global.jpa.entity.BaseEntity;
import jakarta.persistence.Entity;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static jakarta.persistence.CascadeType.PERSIST;
import static jakarta.persistence.CascadeType.REMOVE;

/**
 * 게시글(Post) 엔티티. DB의 post 테이블 한 행(row)에 대응하는 도메인 객체다.
 * <p>
 * [계층 역할] 엔티티 계층 = 데이터 + 그 데이터에 대한 규칙(비즈니스 로직)을 함께 가진다.
 * 예) 글 수정(modify), 댓글 추가/삭제, "작성자만 수정/삭제 가능" 같은 권한 규칙.
 * 이렇게 로직을 엔티티 안에 두는 방식을 "풍부한 도메인 모델(Rich Domain Model)"이라고 하며,
 * 서비스 계층은 이 메서드들을 호출만 하는 얇은 계층이 된다.
 * <p>
 * [애그리거트 루트] 댓글(PostComment)은 항상 "어떤 글에 속한 댓글"이므로, 댓글의 생성/조회/삭제를
 * 모두 Post를 통해서 하도록 설계했다(댓글 전용 Repository가 없는 이유). 이렇게 묶음의 대표 객체를
 * DDD(도메인 주도 설계)에서 "애그리거트 루트(Aggregate Root)"라고 부른다.
 * 외부에서는 루트(Post)만 통해 접근하므로 "댓글은 반드시 글에 속한다" 같은 일관성 규칙을 한 곳에서 지킬 수 있다.
 * <p>
 * id, createDate, modifyDate 필드는 부모 클래스 {@link BaseEntity}에서 물려받는다.
 */
@Entity
@Getter
// JPA는 엔티티를 DB에서 꺼낼 때 리플렉션으로 "기본 생성자"를 호출해 객체를 만든 뒤 필드를 채운다.
// 그래서 @Entity 클래스에는 인자 없는 생성자가 반드시 필요하다.
// (실무에서는 아무나 new Post()를 못 하게 @NoArgsConstructor(access = PROTECTED)로 막는 경우가 많다.)
@NoArgsConstructor
public class Post extends BaseEntity {
    // 여러 글(Many)이 한 회원(One)에게 속한다 → @ManyToOne. DB에는 author_id 외래키(FK) 컬럼으로 저장된다.
    // 주의: @ManyToOne의 기본 fetch 전략은 EAGER(즉시 로딩)다. 즉 Post를 조회할 때마다 Member도 항상 함께 조회된다.
    // 실무에서는 거의 항상 @ManyToOne(fetch = LAZY)(지연 로딩)를 권장한다. 이유:
    //  1) 필요 없는 연관 엔티티까지 매번 조회해서 성능 낭비가 생긴다.
    //  2) postRepository.findAll() 같은 JPQL 조회 시, 글 목록을 먼저 가져온 뒤 각 글의 작성자를 따로 조회하는
    //     "N+1 문제"가 생기기 쉽다 (글 N개 → 추가 쿼리 최대 N번).
    //  3) 어떤 SQL이 나갈지 예측하기 어려워진다.
    // LAZY로 두면 실제로 author의 필드에 접근하는 순간에만 쿼리가 나가고, 한 번에 필요하면 fetch join으로 가져온다.
    // (참고: 강사님 코드에는 fetch = LAZY가 붙어 있지만 이 프로젝트에서는 생략되어 기본값 EAGER로 동작한다.)
    @ManyToOne
    private Member author;
    private String title;
    private String content;

    // 한 글(One)에 여러 댓글(Many) → @OneToMany. 양방향 연관관계의 "반대쪽"이다.
    // mappedBy = "post": 외래키(post_id)는 PostComment.post 필드가 관리(연관관계의 주인)한다는 뜻.
    //   → 이 리스트는 읽기용 거울일 뿐, 이 리스트 때문에 post 테이블에 컬럼이 생기지 않는다.
    // cascade = PERSIST: 리스트에 새 댓글을 add만 해도 Post가 영속 상태라면 flush 시점에 댓글도 함께 INSERT된다.
    //   → 그래서 댓글 저장용 PostCommentRepository가 따로 없어도 된다.
    // cascade = REMOVE: 글을 삭제하면 그 글의 댓글도 함께 DELETE된다(댓글만 고아로 남지 않게).
    // orphanRemoval = true: 리스트에서 remove된 댓글(부모를 잃은 "고아" 객체)은 DB에서도 DELETE된다.
    //   → deleteComment()에서 comments.remove()만 해도 실제 삭제 쿼리가 나가는 이유.
    // @OneToMany의 기본 fetch는 LAZY라서, getComments()로 실제 접근할 때 댓글 조회 쿼리가 나간다.
    // final + 즉시 초기화: 리스트가 null이 되는 일을 막고, 리스트 자체를 다른 객체로 바꿔치기하지 못하게 한다
    // (Hibernate는 이 컬렉션을 자신이 추적하는 컬렉션으로 감싸서 관리하므로 교체하면 문제가 생길 수 있다).
    @OneToMany(mappedBy = "post", cascade = {PERSIST, REMOVE}, orphanRemoval = true)
    private final List<PostComment> comments = new ArrayList<>();

    /**
     * 새 글을 만들 때 쓰는 생성자. id/작성일/수정일은 DB 저장 시점에 자동으로 채워지므로 받지 않는다.
     *
     * @param author  글 작성자
     * @param title   제목
     * @param content 내용
     */
    public Post(Member author, String title, String content) {
        this.author = author;
        this.title = title;
        this.content = content;
    }

    /**
     * 글의 제목과 내용을 수정한다.
     * <p>
     * save()를 따로 호출하지 않아도 DB에 반영된다. 이것이 JPA의 "더티 체킹(변경 감지)"이다.
     * 트랜잭션 안에서 조회한 엔티티는 영속성 컨텍스트가 처음 상태(스냅샷)를 기억해 두었다가,
     * 트랜잭션이 커밋되기 직전(flush) 현재 값과 비교해서 바뀐 필드가 있으면 UPDATE 쿼리를 자동으로 보낸다.
     * 수정일(modifyDate)도 이때 Auditing 기능으로 자동 갱신된다.
     * <p>
     * setter를 열어두는 대신 의미 있는 이름의 메서드(modify)로만 값을 바꾸게 하는 것이 실무에서 권장되는 방식이다.
     *
     * @param title   새 제목
     * @param content 새 내용
     */
    public void modify(String title, String content) {
        this.title = title;
        this.content = content;
    }

    /**
     * 이 글에 댓글을 추가한다(애그리거트 루트를 통한 생성).
     * <p>
     * 양방향 연관관계에서는 양쪽을 모두 맞춰줘야 한다:
     * PostComment 생성자에 this(글)를 넘겨 "주인" 쪽(PostComment.post)을 세팅하고,
     * comments 리스트에도 add해서 메모리상의 객체 상태도 일치시킨다.
     * 실제 INSERT는 cascade = PERSIST 덕분에 flush 시점에 일어난다.
     * (그래서 반환 직후에는 아직 id가 0일 수 있다 → 컨트롤러에서 flush()를 호출하는 이유)
     *
     * @param author  댓글 작성자
     * @param content 댓글 내용
     * @return 새로 만든 댓글 객체
     */
    public PostComment addComment(Member author, String content) {
        PostComment postComment = new PostComment(author, this, content);
        comments.add(postComment);

        return postComment;
    }

    /**
     * 이 글에 달린 댓글 중 id가 일치하는 댓글을 찾는다.
     * <p>
     * DB에 따로 쿼리를 날리는 대신 이 글의 comments 리스트에서 찾는다.
     * 덕분에 "다른 글의 댓글 id"로 요청하면 자연스럽게 못 찾게 되어(Optional.empty), 글-댓글 소속 검증이 함께 된다.
     * (단, 댓글 수가 아주 많다면 전체를 메모리에 올리게 되므로 실무에서는 별도 쿼리를 쓰기도 한다.)
     *
     * @param id 찾을 댓글 id
     * @return 찾은 댓글(없으면 Optional.empty())
     */
    public Optional<PostComment> findCommentById(int id) {
        return comments
                .stream()
                .filter(comment -> comment.getId() == id)
                .findFirst();
    }

    /**
     * 이 글에서 댓글을 삭제한다.
     * <p>
     * 리스트에서 remove만 하면 orphanRemoval = true 설정 때문에 flush 시점에 DELETE 쿼리가 자동으로 나간다.
     *
     * @param postComment 삭제할 댓글
     * @return 실제로 삭제되었으면 true, null이거나 이 글의 댓글이 아니면 false
     */
    public boolean deleteComment(PostComment postComment) {
        if (postComment == null) return false;

        return comments.remove(postComment);
    }

    /**
     * 현재 요청자(actor)가 이 글을 수정할 수 있는지 검사한다. 권한이 없으면 예외를 던진다.
     * <p>
     * 권한 규칙("작성자 본인만 수정 가능")을 컨트롤러가 아닌 엔티티에 둬서, 어디서 수정하든 같은 규칙이 적용되게 한다.
     * 예외는 GlobalExceptionHandler가 받아서 403 응답으로 바꿔준다.
     * ("작성자인가"는 글 데이터를 봐야 알 수 있어서 URL 기반인 SecurityConfig 인가 규칙으로는 처리할 수 없고, 이렇게 직접 검사한다.)
     * 403 Forbidden = "누군지는 알지만(인증됨) 이 작업을 할 권한이 없음". (401은 "누군지 모름 = 로그인 필요")
     *
     * @param actor 현재 로그인한 회원
     * @throws ServiceException 403-1: 작성자가 아닌 경우
     */
    public void checkActorCanModify(Member actor) {
        // equals는 BaseEntity에서 "id가 같으면 같은 엔티티"로 재정의되어 있다.
        // Rq.getActor()가 돌려주는 Member(필터가 넣어 둔 값)는 DB에서 조회한 객체가 아닐 수도 있으므로(액세스 토큰으로 만든 객체),
        // == (주소 비교)가 아니라 equals(id 비교)로 비교해야 한다.
        if (!author.equals(actor))
            throw new ServiceException("403-1", "%d번 글 수정 권한이 없습니다.".formatted(getId()));
    }

    /**
     * 현재 요청자(actor)가 이 글을 삭제할 수 있는지 검사한다. 권한이 없으면 예외를 던진다.
     *
     * @param actor 현재 로그인한 회원
     * @throws ServiceException 403-2: 작성자가 아닌 경우
     */
    public void checkActorCanDelete(Member actor) {
        if (!author.equals(actor))
            throw new ServiceException("403-2", "%d번 글 삭제 권한이 없습니다.".formatted(getId()));
    }
}