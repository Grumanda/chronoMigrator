package de.grumanda;

/**
 * Indicates that migration discovery or a database operation failed.
 *
 * <p>The original failure is available through {@link #getCause()}.
 */
public final class ChronoMigratorException extends RuntimeException {
    /**
     * Creates a migration failure with its underlying cause.
     *
     * @param message description of the failure
     * @param cause original exception
     */
    public ChronoMigratorException(String message, Throwable cause) {
        super(message, cause);
    }
}
