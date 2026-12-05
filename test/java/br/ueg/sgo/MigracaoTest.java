package br.ueg.sgo;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
class MigracaoTest {

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void schemaTemAsVinteEDoisTabelasDeNegocio() {
        Integer total = jdbc.queryForObject(
                "select count(*) from information_schema.tables "
                        + "where table_schema = 'public' and table_name "
                        + "not in ('flyway_schema_history', 'sessao')", Integer.class);
        assertThat(total).isEqualTo(22);
    }

    @Test
    void schemaTemTabelaDeSessao() {
        Integer total = jdbc.queryForObject(
                "select count(*) from information_schema.tables "
                        + "where table_schema = 'public' and table_name = 'sessao'", Integer.class);
        assertThat(total).isEqualTo(1);
    }

    @Test
    void migrationsForamAplicadas() {
        Integer total = jdbc.queryForObject(
                "select count(*) from flyway_schema_history where success = true", Integer.class);
        assertThat(total).isGreaterThanOrEqualTo(2);
    }

    @Test
    void sequenciasIniciamZeradas() {
        Integer po = jdbc.queryForObject("select valor from sequencia where nome = 'PO'", Integer.class);
        assertThat(po).isZero();
    }
}
