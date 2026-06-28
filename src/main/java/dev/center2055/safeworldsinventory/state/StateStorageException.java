package dev.center2055.safeworldsinventory.state;

/**
 * Thrown when a player state file cannot be read or written. Callers MUST treat
 * this as a fail-closed signal: never clear or replace a player's live inventory
 * when this is raised.
 */
public class StateStorageException extends Exception {

    public StateStorageException(String message, Throwable cause) {
        super(message, cause);
    }

    public StateStorageException(String message) {
        super(message);
    }
}
