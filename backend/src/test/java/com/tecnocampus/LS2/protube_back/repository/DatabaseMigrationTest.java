package com.tecnocampus.LS2.protube_back.repository;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationInfo;
import org.flywaydb.core.api.MigrationState;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ScriptUtils;

import java.sql.Connection;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * NFR-01: the Flyway migrations on an empty database and on the ones created by ddl-auto before Flyway. The context
 * itself proves that Hibernate accepts the migrated schema (ddl-auto=validate), so a database with the same schema as
 * the one of the context is valid too. Each old database is a schema of the test PostgreSQL, migrated with the
 * Flyway configuration of the application.
 */
@SpringBootTest(properties = {"pro_tube.store.dir=/tmp/protube/", "pro_tube.load_initial_data=false"})
class DatabaseMigrationTest {

    private static final String OLD_SCHEMA = "old_database";

    @Autowired
    private Flyway flyway;
    @Autowired
    private JdbcTemplate jdbc;
    @Value("${spring.jpa.hibernate.ddl-auto}")
    private String ddlAuto;

    @BeforeEach
    void createOldSchema() {
        jdbc.execute("DROP SCHEMA IF EXISTS " + OLD_SCHEMA + " CASCADE");
        jdbc.execute("CREATE SCHEMA " + OLD_SCHEMA);
    }

    @AfterEach
    void dropOldSchema() {
        jdbc.execute("DROP SCHEMA " + OLD_SCHEMA + " CASCADE");
    }

    @Test
    void anEmptyDatabaseRunsEveryMigrationAndHibernateValidatesIt() {
        assertEquals("validate", ddlAuto);
        MigrationInfo[] applied = flyway.info().applied();
        assertEquals("1", applied[0].getVersion().getVersion());
        assertTrue(Arrays.stream(applied).allMatch(migration -> migration.getState() == MigrationState.SUCCESS));
        assertEquals(0, flyway.info().pending().length);
    }

    @Test
    void aDatabaseOfThePreviousVersionIsBaselinedAndKeepsItsData() {
        createTablesWithoutFlyway();
        insertUser();

        Flyway old = flywayOfOldSchema();
        old.migrate();

        assertEquals(MigrationState.BASELINE, old.info().applied()[0].getState());
        assertEquals("maria", jdbc.queryForObject("SELECT username FROM old_database.users", String.class));
        assertSameSchemaAsTheApplication();
    }

    @Test
    void aDatabaseWithoutTheTokenVersionGetsItAndKeepsItsData() {
        createTablesWithoutFlyway();
        // The version deployed on the Raspberry Pi: the only difference with V1
        jdbc.execute("ALTER TABLE old_database.users DROP COLUMN token_version");
        insertUser();

        flywayOfOldSchema().migrate();

        assertEquals(0L, jdbc.queryForObject(
                "SELECT token_version FROM old_database.users WHERE username = 'maria'", Long.class));
        assertSameSchemaAsTheApplication();
    }

    // V1 is the schema that ddl-auto=update generated, without the flyway_schema_history table
    private void createTablesWithoutFlyway() {
        jdbc.execute((Connection connection) -> {
            String previousSchema = connection.getSchema();
            connection.setSchema(OLD_SCHEMA);
            try {
                ScriptUtils.executeSqlScript(connection,
                        new ClassPathResource("db/migration/V1__initial_schema.sql"));
            } finally {
                connection.setSchema(previousSchema);
            }
            return null;
        });
    }

    private void insertUser() {
        jdbc.update("INSERT INTO old_database.users (username, email, password_hash, created_at) "
                + "VALUES ('maria', 'maria@example.com', 'hash', now())");
    }

    // The settings of application.properties (baseline-on-migrate, baseline-version), on the old schema
    private Flyway flywayOfOldSchema() {
        return Flyway.configure()
                .configuration(flyway.getConfiguration())
                .schemas(OLD_SCHEMA)
                .defaultSchema(OLD_SCHEMA)
                .load();
    }

    private void assertSameSchemaAsTheApplication() {
        List<String> expected = describeSchema("public");
        assertFalse(expected.isEmpty());
        assertEquals(expected, describeSchema(OLD_SCHEMA));
    }

    // Columns, constraints and indexes: validate only checks the columns. The order of the columns does not matter
    private List<String> describeSchema(String schema) {
        return jdbc.queryForList("""
                SELECT concat_ws(' ', 'column', table_name, column_name, data_type, character_maximum_length,
                                 is_nullable, column_default, is_identity) AS line
                FROM information_schema.columns
                WHERE table_schema = ? AND table_name <> 'flyway_schema_history'
                UNION ALL
                SELECT concat_ws(' ', 'constraint', t.relname, c.conname,
                                 replace(pg_get_constraintdef(c.oid), n.nspname || '.', ''))
                FROM pg_constraint c JOIN pg_class t ON t.oid = c.conrelid JOIN pg_namespace n ON n.oid = t.relnamespace
                WHERE n.nspname = ? AND t.relname <> 'flyway_schema_history'
                UNION ALL
                SELECT concat_ws(' ', 'index', replace(indexdef, schemaname || '.', ''))
                FROM pg_indexes
                WHERE schemaname = ? AND tablename <> 'flyway_schema_history'
                ORDER BY line
                """, String.class, schema, schema, schema);
    }
}
