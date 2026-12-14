package com.back.global.app;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * 애플리케이션 전역 설정 클래스.
 * <p>
 * 1) 현재 실행 프로필(dev/test/prod)을 어디서든 static 메서드로 확인할 수 있게 해 주고
 *    (예: BaseInitData에서 {@code AppConfig.isNotProd()}),
 * 2) 비밀번호 암호화에 쓰는 {@link PasswordEncoder} 빈을 등록한다.
 */
@Configuration
public class AppConfig {
    // static 필드: 스프링 빈이 아닌 곳이나 static 메서드에서도 AppConfig.isDev()처럼 바로 쓰기 위해 static으로 보관한다.
    // 스프링은 static 필드에 직접 주입(@Autowired)하지 못하므로, 아래 인스턴스 setter로 주입받아 static에 옮겨 담는 트릭을 쓴다.
    private static Environment environment;

    /**
     * 스프링이 {@link Environment}(프로필·설정값 정보)를 주입해 줄 때 호출되는 setter.
     * 주입받은 값을 static 필드에 저장해 static 메서드에서 사용할 수 있게 한다.
     *
     * @param environment 스프링이 관리하는 환경 정보 객체
     */
    @Autowired
    // @Autowired를 메서드에 붙이면 "setter(메서드) 주입" — 빈 생성 후 스프링이 이 메서드를 호출해 준다.
    public void setEnvironment(Environment environment) {
        AppConfig.environment = environment;
    }

    /**
     * 현재 활성 프로필에 "dev"가 포함되어 있는지 확인한다.
     *
     * @return 개발 환경이면 true
     */
    public static boolean isDev() {
        return environment.matchesProfiles("dev");
    }

    /**
     * 테스트 프로필 여부를 확인하는 메서드.
     * <p>
     * 주의: 현재 구현은 앞에 {@code !}가 붙어 있어서 "test 프로필이 아닐 때" true를 반환한다.
     * 메서드 이름과 반대로 동작하므로 사용할 때 확인이 필요하다. (현재 프로젝트 내에서 호출하는 곳은 없음)
     *
     * @return 구현상: test 프로필이 아니면 true
     */
    public static boolean isTest() {
        return !environment.matchesProfiles("test");
    }

    /**
     * 현재 활성 프로필에 "prod"(운영)가 포함되어 있는지 확인한다.
     *
     * @return 운영 환경이면 true
     */
    public static boolean isProd() {
        return environment.matchesProfiles("prod");
    }

    /**
     * 운영 환경이 아닌지(dev, test 등) 확인한다. 개발 편의 기능을 운영에서 막을 때 사용한다.
     *
     * @return 운영 환경이 아니면 true
     */
    public static boolean isNotProd() {
        return !isProd();
    }

    /**
     * 비밀번호 암호화기 빈 등록.
     * <p>
     * MemberService가 회원가입 시 {@code encode()}로 해시를 저장하고, 로그인 시 {@code matches()}로 비교한다.
     * BCrypt는 매번 랜덤 솔트를 섞는 단방향 해시라서 같은 비밀번호도 매번 다른 해시가 나오고, 복호화도 불가능하다.
     * 반환 타입을 인터페이스(PasswordEncoder)로 둔 것은 나중에 구현체를 바꿔도 사용하는 쪽 코드는 그대로 두기 위함이다.
     *
     * @return BCrypt 기반 PasswordEncoder
     */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}