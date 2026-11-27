package backend;

import com.simesa.backend.BackendApplication;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * Verifica que el contexto de la aplicacion carga correctamente.
 * Se indica explicitamente la clase de configuracion porque el paquete
 * de esta prueba (backend) no es padre de com.simesa.backend.
 * La semilla H2 compatible (data-test.sql) se indica explicitamente porque el
 * valor por defecto de spring.sql.init.data-locations usa classpath*:data.sql,
 * que ademas del data.sql de pruebas tambien cargaria el data.sql principal
 * (sintaxis ON CONFLICT de PostgreSQL, no soportada por H2).
 */
@SpringBootTest(classes = BackendApplication.class, properties = {
        "spring.sql.init.data-locations=optional:classpath:data-test.sql"
})
class BackendApplicationTests {

	@Test
	void contextLoads() {
	}

}
