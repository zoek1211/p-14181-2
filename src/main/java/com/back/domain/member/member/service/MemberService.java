package com.back.domain.member.member.service;

import com.back.domain.member.member.entity.Member;
import com.back.domain.member.member.repository.MemberRepository;
import com.back.global.exception.ServiceException;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 회원 도메인의 비즈니스 로직을 담당하는 서비스.
 * <p>
 * 회원가입(중복 체크 + 비밀번호 암호화), 로그인 시 비밀번호 검증, 회원 조회, accessToken 발급/해석을 맡는다.
 * 컨트롤러(ApiV1MemberController 등), 인증 처리(CustomAuthenticationFilter), 초기 데이터(BaseInitData)가
 * 모두 이 서비스를 통해 회원 기능을 사용한다. 즉 회원 관련 기능의 "단일 창구(facade)" 역할이다.
 * <p>
 * {@code @RequiredArgsConstructor} : final 필드를 받는 생성자를 Lombok이 만들어 준다.
 * 생성자가 하나뿐이면 Spring이 자동으로 그 생성자로 의존성을 주입한다(생성자 주입, 실무 권장 방식).
 * <p>
 * 참고: 이 클래스에는 {@code @Transactional}이 없다. 트랜잭션은 이를 호출하는 컨트롤러 메서드(또는 BaseInitData)에서 열고 있다.
 * 일반적인 실무 관례는 서비스 계층에 트랜잭션을 거는 것이다.
 */
@Service
@RequiredArgsConstructor
public class MemberService {
    private final AuthTokenService authTokenService;
    // AppConfig에서 Bean으로 등록한 BCryptPasswordEncoder가 주입된다.
    // 인터페이스(PasswordEncoder) 타입으로 받아서, 나중에 암호화 알고리즘을 바꿔도 이 코드는 수정할 필요가 없다.
    private final PasswordEncoder passwordEncoder;

    private final MemberRepository memberRepository;

    /**
     * 전체 회원 수를 반환한다. BaseInitData에서 "이미 초기 데이터가 있는지" 확인하는 데 쓴다.
     *
     * @return 회원 수
     */
    public long count() {
        return memberRepository.count();
    }

    /**
     * 회원가입을 처리한다.
     * <ol>
     *   <li>같은 username이 이미 있으면 409-1 예외 (409 Conflict: 리소스 충돌)</li>
     *   <li>비밀번호를 BCrypt로 암호화</li>
     *   <li>Member 생성(이때 apiKey도 랜덤 발급) 후 저장</li>
     * </ol>
     *
     * @param username 아이디
     * @param password 평문 비밀번호 (여기서 암호화된다)
     * @param nickname 닉네임
     * @return 저장된 회원 (id가 채워진 상태)
     * @throws ServiceException 409-1 이미 존재하는 아이디인 경우
     */
    public Member join(String username, String password, String nickname) {
        findByUsername(username)
                // `_` 는 Java 22+의 "이름 없는 변수(unnamed variable)". 람다 파라미터를 쓰지 않는다는 의도를 드러낸다.
                .ifPresent(_ -> {
                    // ServiceException은 GlobalExceptionHandler가 잡아서 resultCode 앞자리(409)를 HTTP 상태코드로 응답한다
                    throw new ServiceException("409-1", "이미 존재하는 아이디입니다.");
                });

        // 비밀번호는 절대 평문으로 저장하지 않는다. BCrypt는 매번 다른 salt를 섞은 단방향 해시를 만든다.
        // 그래서 같은 비밀번호라도 저장되는 값이 매번 다르고, 원래 비밀번호로 되돌릴 수 없다.
        password = passwordEncoder.encode(password);

        Member member = new Member(username, password, nickname);

        // save 후 반환된 객체에는 DB가 생성한 id(IDENTITY 전략)가 채워져 있다
        return memberRepository.save(member);
    }

    /**
     * 로그인 시 입력한 비밀번호가 맞는지 확인한다. 틀리면 예외를 던진다.
     * <p>
     * BCrypt 해시는 매번 결과가 달라서 {@code encode(입력값).equals(저장값)} 으로 비교하면 항상 실패한다.
     * 반드시 {@code passwordEncoder.matches(평문, 저장된해시)}를 써야 한다(저장된 해시 안의 salt를 꺼내 같은 방식으로 비교함).
     *
     * @param member   로그인하려는 회원
     * @param password 사용자가 입력한 평문 비밀번호
     * @throws ServiceException 401-1 비밀번호가 일치하지 않는 경우
     */
    public void checkPassword(Member member, String password) {
        if (!passwordEncoder.matches(password, member.getPassword()))
            throw new ServiceException("401-1", "비밀번호가 일치하지 않습니다.");
    }

    /**
     * 아이디로 회원을 조회한다.
     *
     * @param username 아이디
     * @return 회원 (없으면 Optional.empty())
     */
    public Optional<Member> findByUsername(String username) {
        return memberRepository.findByUsername(username);
    }

    /**
     * apiKey로 회원을 조회한다. accessToken이 없거나 유효하지 않을 때 인증용으로 사용한다.
     *
     * @param apiKey 요청에 담겨 온 apiKey
     * @return 회원 (없으면 Optional.empty())
     */
    public Optional<Member> findByApiKey(String apiKey) {
        return memberRepository.findByApiKey(apiKey);
    }

    /**
     * 회원의 accessToken(JWT)을 발급한다. 실제 작업은 AuthTokenService에 위임한다.
     * <p>
     * AuthTokenService의 메서드는 package-private이라 다른 패키지(컨트롤러, Rq 등)에서는 직접 부를 수 없다.
     * 그래서 이 public 메서드를 통해 바깥에 노출한다.
     *
     * @param member 토큰을 발급할 회원
     * @return JWT 문자열
     */
    public String genAccessToken(Member member) {
        return authTokenService.genAccessToken(member);
    }

    /**
     * accessToken을 검증하고 payload(id, username, name)를 꺼낸다. AuthTokenService에 위임한다.
     *
     * @param accessToken JWT 문자열
     * @return payload Map, 토큰이 유효하지 않으면(만료/위조/형식 오류) null
     */
    public Map<String, Object> payload(String accessToken) {
        return authTokenService.payload(accessToken);
    }

    /**
     * id로 회원을 조회한다.
     *
     * @param id 회원 id
     * @return 회원 (없으면 Optional.empty())
     */
    public Optional<Member> findById(int id) {
        return memberRepository.findById(id);
    }

    /**
     * 전체 회원 목록을 조회한다. 관리자용 회원 목록 API에서 사용한다.
     * (회원 수가 많아지면 실무에서는 페이징(Pageable)을 적용한다)
     *
     * @return 모든 회원
     */
    public List<Member> findAll() {
        return memberRepository.findAll();
    }
}