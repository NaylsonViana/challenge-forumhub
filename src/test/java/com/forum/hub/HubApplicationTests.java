package com.forum.hub;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

/** Sobe a aplicação inteira com o banco H2 em memória (perfil dev) e roda as migrações do Flyway. */
@SpringBootTest
@ActiveProfiles("dev")
class HubApplicationTests {

	@Test
	void contextLoads() {
	}

}
