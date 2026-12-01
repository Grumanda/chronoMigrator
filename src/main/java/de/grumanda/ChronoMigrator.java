package de.grumanda;

import de.grumanda.configuration.ChronoMigratorSpecification;
import de.grumanda.utils.ChronoMigratorScriptFinder;
import de.grumanda.utils.ChronoMigratorScriptFinder.Script;

import java.io.IOException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.Objects;

/**
 * Runs PostgreSQL migrations synchronously using the supplied configuration.
 *
 * <p>Call {@link #migrate()} before starting application components. All pending
 * scripts and their protocol updates run in a single transaction. Migration scripts
 * must not issue transaction-control commands themselves.
 */
public final class ChronoMigrator {
    private final ChronoMigratorSpecification specification;

    /**
     * Creates a migrator for the specified data source and classpath resources.
     *
     * @param specification migration configuration
     * @throws NullPointerException if {@code specification} is {@code null}
     */
    public ChronoMigrator(ChronoMigratorSpecification specification) {
        this.specification = Objects.requireNonNull(specification, "specification must not be null");
    }

    /**
     * Executes all scripts ordered after the last recorded migration.
     *
     * <p>The protocol table is created if necessary. Concurrent migrators are
     * serialized using a PostgreSQL transaction-level advisory lock. If a
     * migration fails, the transaction is rolled back and the failure is
     * propagated to the caller. The application must not ignore the failure
     * if it requires migrations to succeed before startup.
     *
     * @throws ChronoMigratorException if scripts cannot be read, the recorded
     *     migration is missing, or a database operation fails
     */
    public void migrate() {
        try {
            List<Script> scripts = new ChronoMigratorScriptFinder()
                    .findScripts(specification.getScriptPath(), specification.getScriptNamePrefix());
            try (Connection connection = specification.getDataSource().getConnection()) {
                connection.setAutoCommit(false);
                try {
                    migrate(connection, scripts);
                    connection.commit();
                } catch (SQLException | RuntimeException e) {
                    try {
                        connection.rollback();
                    } catch (SQLException rollbackError) {
                        // Preserve the original migration failure if rollback also fails.
                        e.addSuppressed(rollbackError);
                    }
                    throw e;
                }
            }
        } catch (IOException | SQLException e) {
            throw new ChronoMigratorException("Database migration failed", e);
        }
    }

    private void migrate(Connection connection, List<Script> scripts) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            // Hold the lock until commit or rollback, including protocol table creation.
            statement.execute("SELECT pg_advisory_xact_lock(4838356720173542656)");
            statement.execute("CREATE TABLE IF NOT EXISTS \"ChronoMigratorProtocol\" "
                    + "(id INTEGER PRIMARY KEY CHECK (id = 1), script_name TEXT NOT NULL)");
        }

        String lastScript = null;
        try (Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery(
                     "SELECT script_name FROM \"ChronoMigratorProtocol\" WHERE id = 1")) {
            if (result.next()) {
                lastScript = result.getString(1);
                if (lastScript == null) {
                    throw new SQLException("ChronoMigratorProtocol contains a null script name");
                }
            }
        }

        int start = 0;
        if (lastScript != null) {
            // A missing checkpoint is unsafe: the migrator cannot infer where to resume.
            while (start < scripts.size() && !scripts.get(start).name().equals(lastScript)) {
                start++;
            }
            if (start == scripts.size()) {
                throw new SQLException("Last migration '" + lastScript + "' is missing from the configured scripts");
            }
            start++;
        }

        try (Statement statement = connection.createStatement();
             PreparedStatement update = connection.prepareStatement(
                     "INSERT INTO \"ChronoMigratorProtocol\" (id, script_name) VALUES (1, ?) "
                             + "ON CONFLICT (id) DO UPDATE SET script_name = EXCLUDED.script_name")) {
            for (int i = start; i < scripts.size(); i++) {
                Script script = scripts.get(i);
                try {
                    statement.execute(script.sql());
                    update.setString(1, script.name());
                    update.executeUpdate();
                } catch (SQLException e) {
                    throw new SQLException("Migration failed: " + script.name(), e);
                }
            }
        }
    }
}
