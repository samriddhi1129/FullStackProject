package com.examguard.admin;

import static org.assertj.core.api.Assertions.assertThat;

import com.examguard.admin.config.PostgresAdminSeedRunner;
import com.examguard.common.domain.AppUser;
import com.examguard.common.repo.AppUserRepository;
import com.zaxxer.hikari.HikariDataSource;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.HashSet;
import java.util.Set;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;

@SpringBootTest
class PostgresProfileAndTuningTest {

    @Autowired
    private DataSource dataSource;

    @Autowired
    private AppUserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void hikariPoolIsTunedByApplicationAdminYaml() {
        assertThat(dataSource).isInstanceOf(HikariDataSource.class);
        HikariDataSource hikari = (HikariDataSource) dataSource;
        assertThat(hikari.getMaximumPoolSize()).isEqualTo(30);
        assertThat(hikari.getMinimumIdle()).isEqualTo(10);
        assertThat(hikari.getConnectionTimeout()).isEqualTo(5000L);
    }

    @Test
    void postgresInitSqlCreatesAllRequiredTablesCleanly() throws Exception {
        String sql = Files.readString(Path.of("loadtest/postgres/init.sql"))
            .replaceAll("(?m)^--.*$", "");
        try (Connection conn = DriverManager.getConnection(
            "jdbc:h2:mem:pg_init_verify;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE", "sa", "");
             Statement st = conn.createStatement()) {
            for (String stmt : sql.split(";")) {
                String trimmed = stmt.strip();
                if (!trimmed.isEmpty()) {
                    st.execute(trimmed);
                }
            }
            Set<String> tables = new HashSet<>();
            try (ResultSet rs = conn.getMetaData().getTables(null, "public", "%", new String[]{"TABLE"})) {
                while (rs.next()) {
                    tables.add(rs.getString("TABLE_NAME").toLowerCase());
                }
            }
            assertThat(tables).contains(
                "app_user", "exam", "exam_assignment", "exam_session",
                "signal", "flag", "review", "audit_log"
            );
        }
    }

    @Test
    void postgresAdminSeedRunnerIsIdempotentWhenAdminAlreadyExists() {
        AppUser before = userRepository.findByUsername("admin").orElseThrow();
        PostgresAdminSeedRunner runner = new PostgresAdminSeedRunner(userRepository, passwordEncoder, "admin123");
        runner.run(new DefaultApplicationArguments());
        AppUser after = userRepository.findByUsername("admin").orElseThrow();
        assertThat(after.getId()).isEqualTo(before.getId());
    }
}
