package com.back;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * 스프링 애플리케이션이 정상적으로 "켜지는지"만 확인하는 가장 기본적인 테스트 (공부하면서 직접 둔 추가 파일).
 *
 * <p>{@code @SpringBootTest} 는 BackApplication 과 같은 설정으로 스프링 컨텍스트(모든 빈)를 띄운다.
 * 빈 설정 오류, 순환 의존성, 잘못된 yaml 설정, 엔티티 매핑 오류 등이 있으면 컨텍스트가 뜨지 못해 이 테스트가 실패한다.
 *
 * <p>주의: 다른 테스트와 달리 {@code @ActiveProfiles("test")} 가 없어서 application.yaml 의 기본 프로필(dev)로 뜬다.
 * → 메모리 DB 가 아니라 프로젝트 폴더의 H2 파일 DB(./db_dev)에 접속하고, {@code @Transactional} 도 없으므로
 * BaseInitData 가 넣는 초기 데이터가 (DB 가 비어 있다면) 그 파일 DB 에 실제로 저장된다.
 */
@SpringBootTest
class BackApplicationTests {

    /**
     * 본문이 비어 있어도 의미가 있다: 테스트 메서드가 실행되려면 먼저 스프링 컨텍스트가 떠야 하므로,
     * 여기까지 예외 없이 도달하면 "컨텍스트 로딩 성공"이 검증된 것이다.
     */
    @Test
    void contextLoads() {
    }

}
