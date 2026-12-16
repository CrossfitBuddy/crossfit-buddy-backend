package ru.nsu.crossfitbuddy.integration;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.configuration.FluentConfiguration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class OwnWorkoutMigrationIntegrationTest extends AbstractIntegrationTest {
    @Test
    @DisplayName("Обновление общей схемы")
    void preservesExistingComplexesAndSecondsWhenExtendingWorkout() throws SQLException {
        String schema = "workout_" + UUID.randomUUID().toString().replace("-", "");
        var configuration = migrationConfig(schema);
        configuration.target("24").load().migrate();

        try (var connection = DriverManager.getConnection(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
             var statement = connection.createStatement()) {
            connection.setSchema(schema);
            statement.executeUpdate("""
                insert into user_account(email, password_hash) values ('migration@example.com', 'test-only')
                """);
            statement.executeUpdate("""
                insert into workout(title, type, created_by)
                select 'Existing', 'OWN', id from user_account where email = 'migration@example.com'
                """);
            statement.executeUpdate("""
                insert into complex(workout_id, workout_stage_id, complex_format_type, time_limit_seconds, interval_seconds)
                select id, 1, 'EMOM', 1200, 60 from workout where title = 'Existing'
                """);
            statement.executeUpdate("""
                insert into complex(workout_id, workout_stage_id, complex_format_type, target_rounds, created_at)
                select id, 2, 'FOR_TIME', 5, now() + interval '1 second' from workout where title = 'Existing'
                """);

            migrationConfig(schema).load().migrate();

            try (var complexes = statement.executeQuery("""
                    select complex_format_type, time_limit_seconds, interval_seconds, target_rounds
                    from complex join workout on workout.id = complex.workout_id
                    where workout.title = 'Existing' order by complex.position
                    """)) {
                assertThat(complexes.next()).isTrue();
                assertThat(complexes.getString("complex_format_type")).isEqualTo("EMOM");
                assertThat(complexes.getObject("time_limit_seconds")).isEqualTo(1200);
                assertThat(complexes.getObject("interval_seconds")).isEqualTo(60);
                assertThat(complexes.next()).isTrue();
                assertThat(complexes.getString("complex_format_type")).isEqualTo("FOR_TIME");
                assertThat(complexes.getObject("target_rounds")).isEqualTo(5);
                assertThat(complexes.next()).isFalse();
            }

            try (var workout = statement.executeQuery("""
                    select scheduled_at, coach from workout where title = 'Existing'
                    """)) {
                assertThat(workout.next()).isTrue();
                assertThat(workout.getObject("scheduled_at")).isNull();
                assertThat(workout.getObject("coach")).isNull();
            }

            try (var formats = statement.executeQuery("select type from complex_format order by type")) {
                List<String> types = new ArrayList<>();
                while (formats.next()) {
                    types.add(formats.getString("type"));
                }
                assertThat(types).containsExactly("AMRAP", "EMOM", "FOR_TIME", "FREE", "TABATA");
            }

            try (var obsoleteColumns = statement.executeQuery("""
                    select column_name from information_schema.columns
                    where table_schema = current_schema() and (
                        (table_name = 'complex' and column_name in ('params', 'legacy_params', 'workout_format_type'))
                        or (table_name = 'complex_format' and column_name in ('duration_required', 'interval_required'))
                    )
                    """)) {
                assertThat(obsoleteColumns.next()).isFalse();
            }

            try (var obsoleteTables = statement.executeQuery("""
                    select table_name from information_schema.tables
                    where table_schema = current_schema()
                        and table_name in ('workout_format', 'legacy_complex_format')
                    """)) {
                assertThat(obsoleteTables.next()).isFalse();
            }
        } finally {
            configuration.cleanDisabled(false).load().clean();
        }
    }

    private FluentConfiguration migrationConfig(String schema) {
        return Flyway.configure().dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .schemas(schema).defaultSchema(schema);
    }
}
