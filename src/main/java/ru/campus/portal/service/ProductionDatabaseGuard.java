package ru.campus.portal.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.sql.init.dependency.DependsOnDatabaseInitialization;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
@Profile("prod | production")
@DependsOnDatabaseInitialization
public class ProductionDatabaseGuard {
    static final String SAFE_RUNTIME = """
        SELECT current_user = session_user AND current_user <> ?
          AND NOT (rolsuper OR rolcreatedb OR rolcreaterole OR rolreplication OR rolbypassrls)
          AND NOT EXISTS (SELECT FROM pg_auth_members WHERE member = r.oid)
          AND NOT has_database_privilege(current_database(), 'CREATE')
          AND NOT has_schema_privilege(current_schema(), 'CREATE')
          AND has_schema_privilege(current_schema(), 'USAGE')
          AND NOT has_table_privilege('flyway_schema_history', 'SELECT, INSERT, UPDATE, DELETE, TRUNCATE')
          AND NOT has_table_privilege('audit_log', 'UPDATE, DELETE, TRUNCATE')
          AND has_table_privilege('audit_log', 'INSERT')
          AND has_table_privilege('user_accounts', 'SELECT')
          AND NOT EXISTS (
              SELECT FROM pg_class c JOIN pg_namespace n ON c.relnamespace = n.oid
              WHERE n.nspname = current_schema() AND c.relkind IN ('r','p')
                AND (c.relowner = r.oid OR has_table_privilege(c.oid, 'DELETE, TRUNCATE, TRIGGER, REFERENCES'))
          )
        FROM pg_roles r WHERE rolname = current_user
        """;

    public ProductionDatabaseGuard(JdbcTemplate db, @Value("${spring.flyway.user}") String migrationUser) {
        if (migrationUser.isBlank() || !Boolean.TRUE.equals(
                db.queryForObject(SAFE_RUNTIME, Boolean.class, migrationUser))) {
            throw new IllegalStateException("Unsafe PostgreSQL runtime privileges or missing role separation");
        }
    }
}
