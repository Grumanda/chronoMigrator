package de.grumanda.utils;

import io.github.classgraph.ClassGraph;
import io.github.classgraph.Resource;
import io.github.classgraph.ScanResult;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Discovers and validates migration scripts in classpath directories and JARs.
 */
public final class ChronoMigratorScriptFinder {
    private static final DateTimeFormatter TIMESTAMP_FORMAT =
            DateTimeFormatter.ofPattern("uuuu_MM_dd_HHmm").withResolverStyle(ResolverStyle.STRICT);

    /** Creates a finder for migration resources on the classpath. */
    public ChronoMigratorScriptFinder() {
    }

    /**
     * A validated migration script and the timestamp extracted from its filename.
     *
     * @param name script filename without its directory
     * @param sql complete UTF-8-decoded SQL content
     * @param timestamp date and time encoded in the filename
     */
    public record Script(String name, String sql, LocalDateTime timestamp) {}
    private record ScriptResource(String name, LocalDateTime timestamp, Resource resource) {}

    /**
     * Finds scripts directly within a classpath directory and orders them by
     * timestamp, then by full filename.
     *
     * <p>Matching filenames use the format
     * {@code <prefix>.yyyy_MM_dd_HHmm_<description>.sql}. Files in subdirectories
     * and files with other prefixes are ignored.
     *
     * @param scriptPath relative classpath directory without a trailing slash
     * @param prefix filename prefix to select
     * @return an immutable, ordered list of scripts
     * @throws IOException if no scripts are found or a matching script has an
     *     invalid name, timestamp, content, or duplicate filename
     */
    public List<Script> findScripts(String scriptPath, String prefix) throws IOException {
        Pattern namePattern = Pattern.compile(Pattern.quote(prefix)
                + "\\.(\\d{4}_\\d{2}_\\d{2}_\\d{4})_(.+)\\.sql");
        String directory = scriptPath + "/";
        List<Script> scripts = new ArrayList<>();
        List<ScriptResource> resources = new ArrayList<>();
        Set<String> names = new HashSet<>();

        try (ScanResult scan = new ClassGraph().acceptPaths(scriptPath).scan()) {
            for (Resource resource : scan.getAllResources()) {
                String path = resource.getPath();
                if (!path.startsWith(directory)) {
                    continue;
                }
                String name = path.substring(directory.length());
                if (name.contains("/") || !name.startsWith(prefix + ".") || !name.endsWith(".sql")) {
                    continue;
                }
                Matcher matcher = namePattern.matcher(name);
                if (!matcher.matches()) {
                    throw new IOException("Invalid migration filename: " + name);
                }
                LocalDateTime timestamp;
                try {
                    timestamp = LocalDateTime.parse(matcher.group(1), TIMESTAMP_FORMAT);
                } catch (DateTimeParseException e) {
                    throw new IOException("Invalid migration timestamp: " + name, e);
                }
                if (!names.add(name)) {
                    throw new IOException("Duplicate migration filename on classpath: " + name);
                }
                resources.add(new ScriptResource(name, timestamp, resource));
            }
            // Validate every name before loading content, including duplicate names across classpath roots.
            for (ScriptResource scriptResource : resources) {
                String name = scriptResource.name();
                String sql;
                try (Resource resource = scriptResource.resource()) {
                    sql = StandardCharsets.UTF_8.newDecoder()
                            .onMalformedInput(CodingErrorAction.REPORT)
                            .onUnmappableCharacter(CodingErrorAction.REPORT)
                            .decode(ByteBuffer.wrap(resource.load())).toString();
                } catch (CharacterCodingException e) {
                    throw new IOException("Migration is not valid UTF-8: " + name, e);
                }
                if (sql.isBlank()) {
                    throw new IOException("Migration is empty: " + name);
                }
                scripts.add(new Script(name, sql, scriptResource.timestamp()));
            }
        }
        if (scripts.isEmpty()) {
            throw new IOException("No migration scripts found in classpath directory '" + scriptPath
                    + "' with prefix '" + prefix + "'");
        }
        scripts.sort(Comparator.comparing(Script::timestamp).thenComparing(Script::name));
        return List.copyOf(scripts);
    }
}
