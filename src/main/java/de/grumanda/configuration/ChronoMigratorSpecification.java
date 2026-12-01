package de.grumanda.configuration;

import javax.sql.DataSource;
import java.util.Objects;

/**
 * Configures the data source and classpath location of PostgreSQL migrations.
 *
 * <p>Use {@link #builder()} to provide all required settings in order. Script
 * filenames must follow {@code <prefix>.yyyy_MM_dd_HHmm_<description>.sql}.
 */
public class ChronoMigratorSpecification {

    private final DataSource dataSource;
    private final String scriptPath;
    private final String scriptNamePrefix;

    private ChronoMigratorSpecification(Builder builder) {
        this.dataSource = builder.dataSource;
        this.scriptPath = builder.scriptPath;
        this.scriptNamePrefix = builder.scriptNamePrefix;
    }

    /**
     * Starts the staged configuration builder.
     *
     * @return the stage accepting the data source
     */
    public static DataSourceStage builder() {
        return new Builder();
    }

    /**
     * Returns the data source used to obtain migration connections.
     *
     * @return the configured data source
     */
    public DataSource getDataSource() {
        return dataSource;
    }

    /**
     * Returns the classpath directory containing the migration scripts.
     *
     * @return the relative classpath directory
     */
    public String getScriptPath() {
        return scriptPath;
    }

    /**
     * Returns the filename prefix used to select migration scripts.
     *
     * @return the configured prefix
     */
    public String getScriptNamePrefix() {
        return scriptNamePrefix;
    }

    /** The first builder stage, which requires a data source. */
    public interface DataSourceStage {
        /**
         * Sets the PostgreSQL data source.
         *
         * @param dataSource data source for obtaining database connections
         * @return the script-path stage
         * @throws NullPointerException if {@code dataSource} is {@code null}
         */
        ScriptPathStage dataSource(DataSource dataSource);
    }

    /** The builder stage that selects the classpath directory. */
    public interface ScriptPathStage {
        /**
         * Sets the classpath directory containing scripts directly within it.
         *
         * @param scriptPath relative resource directory without leading or trailing
         *     slashes, for example {@code db/migration}
         * @return the script-prefix stage
         * @throws NullPointerException if {@code scriptPath} is {@code null}
         * @throws IllegalArgumentException if the path is blank or malformed
         */
        ScriptNamePrefixStage scriptPath(String scriptPath);
    }

    /** The builder stage that selects the migration filename prefix. */
    public interface ScriptNamePrefixStage {
        /**
         * Sets the prefix preceding the period and timestamp in each script name.
         *
         * @param scriptNamePrefix non-blank filename prefix without path separators
         * @return the final build stage
         * @throws NullPointerException if {@code scriptNamePrefix} is {@code null}
         * @throws IllegalArgumentException if the prefix is blank or contains a separator
         */
        BuildStage scriptNamePrefix(String scriptNamePrefix);
    }

    /** The final builder stage, which creates the configuration. */
    public interface BuildStage {
        /**
         * Creates the configuration from the supplied settings.
         *
         * @return the completed specification
         */
        ChronoMigratorSpecification build();
    }

    private static final class Builder implements DataSourceStage, ScriptPathStage, ScriptNamePrefixStage, BuildStage {

        private DataSource dataSource;
        private String scriptPath;
        private String scriptNamePrefix;

        @Override
        public ScriptPathStage dataSource(DataSource dataSource) {
            this.dataSource = Objects.requireNonNull(dataSource, "dataSource must not be null");
            return this;
        }

        @Override
        public ScriptNamePrefixStage scriptPath(String scriptPath) {
            this.scriptPath = Objects.requireNonNull(scriptPath, "scriptPath must not be null");
            if (scriptPath.isBlank() || scriptPath.startsWith("/") || scriptPath.endsWith("/")
                    || scriptPath.contains("\\") || scriptPath.contains("//")
                    || scriptPath.equals(".") || scriptPath.equals("..")
                    || scriptPath.startsWith("../") || scriptPath.contains("/../")
                    || scriptPath.endsWith("/..") || scriptPath.contains("/./")
                    || scriptPath.startsWith("./") || scriptPath.endsWith("/.")) {
                throw new IllegalArgumentException("scriptPath must be a non-empty relative classpath directory without trailing slash");
            }
            return this;
        }

        @Override
        public BuildStage scriptNamePrefix(String scriptNamePrefix) {
            this.scriptNamePrefix = Objects.requireNonNull(scriptNamePrefix, "scriptNamePrefix must not be null");
            if (scriptNamePrefix.isBlank() || scriptNamePrefix.contains("/") || scriptNamePrefix.contains("\\")) {
                throw new IllegalArgumentException("scriptNamePrefix must be a non-empty filename prefix");
            }
            return this;
        }

        @Override
        public ChronoMigratorSpecification build() {
            return new ChronoMigratorSpecification(this);
        }
    }
}
