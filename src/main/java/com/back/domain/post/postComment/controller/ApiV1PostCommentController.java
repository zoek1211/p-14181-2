package com.back.domain.post.postComment.controller;

import com.back.domain.member.member.entity.Member;
import com.back.domain.post.post.entity.Post;
import com.back.domain.post.post.service.PostService;
import com.back.domain.post.postComment.dto.PostCommentDto;
import com.back.domain.post.postComment.entity.PostComment;
import com.back.global.rq.Rq;
import com.back.global.rsData.RsData;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 댓글(PostComment) REST API 컨트롤러. URL: /api/v1/posts/{postId}/comments
 * <p>
 * URL이 "글 아래의 댓글" 형태로 중첩되어 있다. 댓글은 항상 특정 글에 속한 하위 리소스이기 때문에
 * REST에서는 이런 계층형 URL을 쓰는 것이 일반적이다.
 * <p>
 * 댓글 전용 서비스/리포지토리 없이 PostService와 Post 엔티티(애그리거트 루트)를 통해 댓글을 다룬다:
 * 먼저 글을 찾고 → 그 글의 comments에서 댓글을 찾는 순서. 그래서 다른 글의 댓글 id를 넣으면 404가 된다.
 * <p>
 * [권한] 조회(GET)는 누구나, 작성/수정/삭제는 로그인 필요. 이 구분은 SecurityConfig의 인가 규칙이
 * 컨트롤러 앞단에서 처리한다(GET 댓글 조회 URL만 permitAll, 나머지는 authenticated()).
 * 그래서 작성/수정/삭제 메서드의 {@code rq.getActor()}는 필터가 넣어 둔 로그인 회원을 꺼내기만 하고,
 * 컨트롤러는 "댓글 작성자 본인인가" 같은 소유권 검사(403-1/403-2)만 담당한다.
 * <p>
 * [공통 에러 응답]
 * <ul>
 *   <li>401-1: 로그인 정보 없음 (SecurityConfig의 authenticationEntryPoint)</li>
 *   <li>401-2 / 401-3: Bearer 형식 아님 / API 키 무효 (CustomAuthenticationFilter)</li>
 *   <li>404-1: 글 또는 댓글이 없음 (Optional.get()의 NoSuchElementException을 GlobalExceptionHandler가 변환)</li>
 *   <li>400-1: 요청 본문 검증 실패</li>
 * </ul>
 */
@RestController
// 클래스 레벨 URL에도 {postId} 같은 경로 변수를 쓸 수 있고, 각 메서드에서 @PathVariable int postId로 받는다.
@RequestMapping("/api/v1/posts/{postId}/comments")
@RequiredArgsConstructor
// Swagger 문서용 그룹 이름/설명.
@Tag(name = "ApiV1PostCommentController", description = "API 댓글 컨트롤러")
// Swagger UI에서 Bearer 토큰 인증을 적용해 테스트할 수 있게 하는 문서용 설정.
@SecurityRequirement(name = "bearerAuth")
public class ApiV1PostCommentController {
    private final PostService postService;
    private final Rq rq;

    /**
     * 특정 글의 댓글 목록 조회.
     * <p>
     * GET /api/v1/posts/{postId}/comments — 권한: 누구나.
     * 성공: PostCommentDto 배열(HTTP 200). 실패: 404-1(글 없음).
     *
     * @param postId 글 id
     * @return 댓글 목록(DTO)
     */
    @GetMapping
    // post.getComments()는 지연 로딩(LAZY) 컬렉션이라 트랜잭션(영속성 컨텍스트)이 살아 있는 동안 접근해야 한다.
    // 트랜잭션 밖에서 접근하면 LazyInitializationException이 날 수 있다(OSIV 설정에 따라 다름).
    @Transactional(readOnly = true)
    @Operation(summary = "다건 조회")
    public List<PostCommentDto> getItems(
            @PathVariable int postId
    ) {
        Post post = postService.findById(postId).get();

        // 이 시점에 댓글 SELECT 쿼리가 실행된다(지연 로딩). 엔티티 대신 DTO 목록으로 변환해서 반환한다.
        return post.getComments()
                .stream()
                .map(PostCommentDto::new)
                .toList();
    }

    /**
     * 댓글 단건 조회.
     * <p>
     * GET /api/v1/posts/{postId}/comments/{id} — 권한: 누구나.
     * 성공: PostCommentDto(HTTP 200). 실패: 404-1(글 또는 댓글 없음, 또는 다른 글의 댓글).
     *
     * @param postId 글 id
     * @param id     댓글 id
     * @return 댓글 정보(DTO)
     */
    @GetMapping("/{id}")
    @Transactional(readOnly = true)
    @Operation(summary = "단건 조회")
    public PostCommentDto getItem(
            @PathVariable int postId,
            @PathVariable int id
    ) {
        Post post = postService.findById(postId).get();
        // 글을 통해 댓글을 찾으므로 "이 글에 속한 댓글인지"가 자동으로 검증된다.
        PostComment postComment = post.findCommentById(id).get();

        return new PostCommentDto(postComment);
    }

    /**
     * 댓글 삭제.
     * <p>
     * DELETE /api/v1/posts/{postId}/comments/{id} — 권한: 로그인 + 댓글 작성자 본인만.
     * 성공: 200-1. 실패: 401-x, 404-1(글/댓글 없음), 403-2(작성자 아님).
     *
     * @param postId 글 id
     * @param id     삭제할 댓글 id
     * @return 결과 코드와 메시지
     */
    @DeleteMapping("/{id}")
    @Transactional
    @Operation(summary = "삭제")
    public RsData<Void> delete(
            @PathVariable int postId,
            @PathVariable int id
    ) {
        // 필터가 Rq에 넣어 둔 로그인 회원. 비로그인 요청은 SecurityConfig 단계에서 이미 401-1로 막혔으므로 null이 아니다.
        Member actor = rq.getActor();

        Post post = postService.findById(postId).get();
        PostComment postComment = post.findCommentById(id).get();

        // 인가 체크(소유권): 작성자 본인이 아니면 403-2 예외. URL만으로는 알 수 없고 데이터를 봐야 하므로 SecurityConfig가 아니라 여기서 검사한다.
        postComment.checkActorCanDelete(actor);

        // Post.comments에서 제거 → orphanRemoval = true 때문에 커밋 시 DELETE 쿼리가 실행된다.
        postService.deleteComment(post, postComment);

        // 삭제 후에도 postComment 객체는 메모리에 남아 있으므로 getId()로 메시지를 만들 수 있다.
        return new RsData<>(
                "200-1",
                "%d번 댓글이 삭제되었습니다.".formatted(postComment.getId())
        );
    }


    /**
     * 댓글 수정 요청 본문(JSON). {@code @NotBlank}: 빈 값/공백만 불가, {@code @Size}: 2~100자.
     * 파라미터에 {@code @Valid}가 있어야 이 검증이 실제로 실행된다.
     */
    public record PostCommentModifyReqBody(
            @NotBlank
            @Size(min = 2, max = 100)
            String content
    ) {
    }

    /**
     * 댓글 수정.
     * <p>
     * PUT /api/v1/posts/{postId}/comments/{id} — 권한: 로그인 + 댓글 작성자 본인만.
     * 성공: 200-1. 실패: 401-x, 404-1(글/댓글 없음), 403-1(작성자 아님), 400-1(검증 실패).
     *
     * @param postId  글 id
     * @param id      수정할 댓글 id
     * @param reqBody 새 댓글 내용
     * @return 결과 코드와 메시지
     */
    @PutMapping("/{id}")
    @Transactional
    @Operation(summary = "수정")
    public RsData<Void> modify(
            @PathVariable int postId,
            @PathVariable int id,
            // JSON 본문 → record 변환(@RequestBody) 후 제약 조건 검증(@Valid). 실패 시 400-1.
            @RequestBody @Valid PostCommentModifyReqBody reqBody
    ) {
        Member actor = rq.getActor();

        Post post = postService.findById(postId).get();
        PostComment postComment = post.findCommentById(id).get();

        // 인가 체크: 작성자 본인이 아니면 403-1 예외.
        postComment.checkActorCanModify(actor);

        // save() 없이 값만 바꾼다 → 트랜잭션 커밋 시 더티 체킹으로 UPDATE.
        postService.modifyComment(postComment, reqBody.content);

        return new RsData<>(
                "200-1",
                "%d번 댓글이 수정되었습니다.".formatted(postComment.getId())
        );
    }


    /**
     * 댓글 작성 요청 본문(JSON). 내용은 2~100자, 공백만 있는 값은 불가.
     */
    public record PostCommentWriteReqBody(
            @NotBlank
            @Size(min = 2, max = 100)
            String content
    ) {
    }

    /**
     * 댓글 작성.
     * <p>
     * POST /api/v1/posts/{postId}/comments — 권한: 로그인 필요(작성자는 현재 로그인 회원).
     * 성공: 201-1 + 작성된 댓글(PostCommentDto). 실패: 401-x, 404-1(글 없음), 400-1(검증 실패).
     *
     * @param postId  댓글을 달 글 id
     * @param reqBody 댓글 내용
     * @return 결과 코드, 메시지, 작성된 댓글 DTO
     */
    @PostMapping
    @Transactional
    @Operation(summary = "작성")
    public RsData<PostCommentDto> write(
            @PathVariable int postId,
            // @Valid와 @RequestBody는 순서가 바뀌어도 동작은 같다.
            @Valid @RequestBody PostCommentWriteReqBody reqBody
    ) {
        Member actor = rq.getActor();

        Post post = postService.findById(postId).get();

        // 글의 comments 리스트에 추가만 된 상태. 아직 INSERT 전이라 postComment.getId()는 0이다.
        PostComment postComment = postService.writeComment(actor, post, reqBody.content);

        // 왜 flush()? 댓글은 save()가 아니라 cascade = PERSIST로 저장되므로 INSERT가 커밋 직전(flush)까지 미뤄진다.
        // 그런데 아래 응답 메시지/DTO에 새 댓글의 id가 필요하므로, 지금 강제로 flush해서 INSERT를 실행하고
        // DB가 만든 id(IDENTITY 전략)를 엔티티에 채워 넣는다. flush는 커밋이 아니므로 트랜잭션은 계속 유지된다.
        postService.flush();

        return new RsData<>(
                "201-1",
                "%d번 댓글이 작성되었습니다.".formatted(postComment.getId()),
                new PostCommentDto(postComment)
        );
    }
}