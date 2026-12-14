package com.back.domain.post.post.controller;

import com.back.domain.member.member.entity.Member;
import com.back.domain.post.post.dto.PostDto;
import com.back.domain.post.post.entity.Post;
import com.back.domain.post.post.service.PostService;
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
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 글(Post) REST API 컨트롤러. URL: /api/v1/posts
 * <p>
 * [계층 역할] 컨트롤러 계층 = HTTP 요청을 받아 입력값을 검증하고, 서비스/엔티티를 호출한 뒤, 결과를 DTO/RsData로 응답한다.
 * <p>
 * [권한] 로그인 필요 여부는 SecurityConfig의 인가 규칙이 컨트롤러 앞단에서 판단한다.
 * 조회(GET)는 permitAll이라 비로그인도 가능하고, 작성/수정/삭제는 authenticated() 규칙에 걸려 로그인이 필요하다.
 * 로그인하지 않았으면 컨트롤러에 도달하기 전에 401-1이 응답되므로, 작성/수정/삭제 메서드 안의
 * {@code rq.getActor()}는 CustomAuthenticationFilter가 넣어 둔 로그인 회원을 꺼내기만 한다.
 * 컨트롤러가 직접 하는 일은 "이 글의 작성자인가" 같은 소유권 검사(403-1/403-2)다.
 * <p>
 * [공통 에러 응답]
 * <ul>
 *   <li>401-1: 로그인 정보 없음 (SecurityConfig의 authenticationEntryPoint)</li>
 *   <li>401-2: Authorization 헤더가 Bearer 형식이 아님 / 401-3: API 키가 유효하지 않음 (CustomAuthenticationFilter)</li>
 *   <li>404-1: 해당 id의 글이 없음 (Optional.get()이 던지는 NoSuchElementException → GlobalExceptionHandler)</li>
 *   <li>400-1: 요청 본문 검증(@Valid) 실패 또는 JSON 형식 오류 (GlobalExceptionHandler)</li>
 * </ul>
 * <p>
 * URL에 "v1"을 넣는 것은 API 버전 관리 관례다. 나중에 응답 형식을 크게 바꿔야 할 때 v2를 새로 만들어
 * 기존 클라이언트(v1 사용)를 깨뜨리지 않을 수 있다.
 */
// @RestController = @Controller + @ResponseBody. 반환값을 뷰 이름이 아니라 HTTP 응답 본문(JSON)으로 직렬화한다.
@RestController
// 클래스에 @Validated를 붙이면 스프링이 AOP로 메서드 파라미터 자체에 붙은 제약 조건
// (예: @PathVariable @Min(1) int id)을 검사하고, 위반 시 ConstraintViolationException → 400-1이 된다.
// (@RequestBody 객체 내부 검증은 @Valid로 동작한다. 현재 이 클래스에는 단일 파라미터 제약이 없어서 실질적 효과는 거의 없다.)
@Validated
// 이 클래스의 모든 메서드 URL 앞에 /api/v1/posts가 붙는다.
@RequestMapping("/api/v1/posts")
@RequiredArgsConstructor
// Swagger(OpenAPI) 문서에서 이 컨트롤러의 API들을 하나의 그룹(태그)으로 묶어 보여준다.
@Tag(name = "ApiV1PostController", description = "API 글 컨트롤러")
// Swagger UI에서 "bearerAuth"라는 이름의 인증 방식(Authorization: Bearer ...)을 이 API들에 적용한다.
// → Swagger 화면의 Authorize 버튼으로 토큰을 넣고 테스트할 수 있게 하는 문서용 설정이다(실제 보안 검사는 아님).
@SecurityRequirement(name = "bearerAuth")
public class ApiV1PostController {
    private final PostService postService;
    // 현재 HTTP 요청에 대한 정보(로그인 회원, 헤더, 쿠키)를 다루는 도우미 객체.
    private final Rq rq;

    /**
     * 글 목록(다건) 조회.
     * <p>
     * GET /api/v1/posts — 권한: 누구나(비로그인 가능).
     * 성공 시 RsData로 감싸지 않고 PostDto 배열(JSON 배열)을 바로 반환한다(HTTP 200).
     *
     * @return 전체 글 목록(DTO)
     */
    @GetMapping
    // readOnly = true: 조회 전용 트랜잭션. Hibernate가 스냅샷 저장/더티 체킹을 생략해서 약간 더 효율적이고,
    // "이 메서드는 데이터를 바꾸지 않는다"는 의도를 코드로 드러낸다.
    // 또 트랜잭션 안에서 DTO 변환을 해야 연관 엔티티(author) 접근 시 문제가 없다.
    @Transactional(readOnly = true)
    // Swagger 문서에 표시될 API 한 줄 설명.
    @Operation(summary = "다건 조회")
    public List<PostDto> getItems() {
        List<Post> items = postService.findAll();

        // 엔티티를 그대로 반환하지 않고 DTO로 변환한다(민감 정보 노출/순환 참조/지연 로딩 문제 방지).
        return items
                .stream()
                .map(PostDto::new)
                .toList();
    }

    /**
     * 글 단건 조회.
     * <p>
     * GET /api/v1/posts/{id} — 권한: 누구나(비로그인 가능).
     * 성공: PostDto(HTTP 200). 실패: 404-1(글 없음).
     *
     * @param id URL 경로의 글 id
     * @return 글 정보(DTO)
     */
    @GetMapping("/{id}")
    @Transactional(readOnly = true)
    @Operation(summary = "단건 조회")
    public PostDto getItem(
            // @PathVariable: URL 경로의 {id} 부분을 int로 변환해서 받는다. (숫자가 아니면 400 계열 에러)
            // 참고: SecurityConfig의 공개 규칙은 숫자 id({id:\d+})에만 매칭되므로, 숫자가 아닌 경로에 비로그인으로 접근하면 401-1이 먼저 나간다.
            @PathVariable int id
    ) {
        // Optional.get(): 값이 없으면 NoSuchElementException → GlobalExceptionHandler가 404-1로 변환한다.
        // (실무에서는 orElseThrow(() -> new ServiceException("404-1", "...")) 처럼 의도를 명확히 쓰는 편이 더 좋다.)
        Post post = postService.findById(id).get();

        return new PostDto(post);
    }

    /**
     * 글 삭제.
     * <p>
     * DELETE /api/v1/posts/{id} — 권한: 로그인 필요 + 글 작성자 본인만.
     * 성공: 200-1. 실패: 401-x(로그인 문제), 404-1(글 없음), 403-2(작성자 아님).
     *
     * @param id 삭제할 글 id
     * @return 결과 코드와 메시지(data 없음)
     */
    @DeleteMapping("/{id}")
    // 데이터를 변경하므로 일반 트랜잭션. 메서드가 정상 종료되면 커밋, 런타임 예외가 나면 롤백된다.
    @Transactional
    @Operation(summary = "삭제")
    public RsData<Void> delete(@PathVariable int id) {
        // 현재 로그인한 회원(필터가 넣어 둔 값). 비로그인 요청은 SecurityConfig에서 이미 401-1로 막혔으므로 여기서는 null이 아니다.
        Member actor = rq.getActor();

        Post post = postService.findById(id).get();

        // 인가(Authorization) 체크: "로그인했는가"(인증)와 별개로 "이 글을 지울 자격이 있는가"를 확인한다.
        // 규칙은 엔티티에 있고 실패 시 403-2 예외를 던진다.
        post.checkActorCanDelete(actor);

        postService.delete(post);

        // RsData의 resultCode 앞자리(200)가 ResponseAspect에 의해 실제 HTTP 상태 코드로 설정된다.
        return new RsData<>(
                "200-1",
                "%d번 글이 삭제되었습니다.".formatted(id)
        );
    }


    /**
     * 글 작성 요청 본문(JSON)을 담는 DTO.
     * <p>
     * record는 불변이고 코드가 짧아서 요청 DTO로 쓰기 좋다. Jackson이 JSON의 title/content를 생성자 인자로 넣어 만든다.
     * 이 컨트롤러에서만 쓰이므로 컨트롤러 안의 중첩(nested) record로 선언했다.
     * <p>
     * Bean Validation 애너테이션:
     * {@code @NotBlank} = null, "", "   "(공백만) 모두 불허. {@code @Size} = 문자열 길이 범위 제한.
     * 이 제약들은 파라미터에 {@code @Valid}가 붙어 있어야 실제로 검사된다.
     */
    public record PostWriteReqBody(
            @NotBlank
            @Size(min = 2, max = 100)
            String title,
            @NotBlank
            @Size(min = 2, max = 5000)
            String content
    ) {
    }

    /**
     * 글 작성.
     * <p>
     * POST /api/v1/posts — 권한: 로그인 필요(작성자는 현재 로그인 회원으로 자동 지정).
     * 성공: 201-1 + 작성된 글(PostDto). 실패: 401-x(로그인 문제), 400-1(입력값 검증 실패).
     * 201 Created는 "새 리소스가 만들어졌다"는 뜻으로, 생성 API의 표준 상태 코드다.
     *
     * @param reqBody 제목/내용이 담긴 요청 본문
     * @return 결과 코드, 메시지, 작성된 글 DTO
     */
    @PostMapping
    @Transactional
    @Operation(summary = "작성")
    public RsData<PostDto> write(
            // @RequestBody: HTTP 요청 본문의 JSON을 PostWriteReqBody 객체로 변환한다.
            // @Valid: 변환된 객체의 @NotBlank/@Size 규칙을 검사한다. 위반 시 MethodArgumentNotValidException → 400-1.
            @RequestBody @Valid PostWriteReqBody reqBody
    ) {
        // 작성자를 요청 본문으로 받지 않고 로그인 정보에서 꺼낸다 → 남의 이름으로 글을 쓰는 위조를 막는다.
        Member actor = rq.getActor();

        // record의 필드는 같은 클래스(중첩 record 포함) 안에서는 reqBody.title처럼 직접 접근할 수 있다(private 필드).
        // 외부에서는 reqBody.title() 접근자 메서드를 쓴다.
        Post post = postService.write(actor, reqBody.title, reqBody.content);

        return new RsData<>(
                "201-1",
                "%d번 글이 작성되었습니다.".formatted(post.getId()),
                new PostDto(post)
        );
    }


    /**
     * 글 수정 요청 본문(JSON)을 담는 DTO. 검증 규칙은 작성용과 같지만,
     * 작성/수정이 나중에 서로 다르게 바뀔 수 있으므로 요청 DTO를 따로 둔다(실무에서도 흔한 방식).
     */
    public record PostModifyReqBody(
            @NotBlank
            @Size(min = 2, max = 100)
            String title,
            @NotBlank
            @Size(min = 2, max = 5000)
            String content
    ) {
    }

    /**
     * 글 수정.
     * <p>
     * PUT /api/v1/posts/{id} — 권한: 로그인 필요 + 글 작성자 본인만.
     * 성공: 200-1. 실패: 401-x(로그인 문제), 404-1(글 없음), 403-1(작성자 아님), 400-1(입력값 검증 실패).
     * PUT은 리소스 전체(여기선 제목+내용)를 교체하는 의미의 HTTP 메서드다. (일부만 바꾸는 건 보통 PATCH)
     *
     * @param id      수정할 글 id
     * @param reqBody 새 제목/내용
     * @return 결과 코드와 메시지(data 없음)
     */
    @PutMapping("/{id}")
    @Transactional
    @Operation(summary = "수정")
    public RsData<Void> modify(
            @PathVariable int id,
            @RequestBody @Valid PostModifyReqBody reqBody
    ) {
        Member actor = rq.getActor();

        Post post = postService.findById(id).get();

        // 작성자 본인이 아니면 403-1 예외.
        post.checkActorCanModify(actor);

        // save() 없이 엔티티 값만 바꾼다. @Transactional이 끝날 때 더티 체킹으로 UPDATE가 실행된다.
        postService.modify(post, reqBody.title, reqBody.content);

        return new RsData<>(
                "200-1",
                "%d번 글이 수정되었습니다.".formatted(post.getId())
        );
    }
}