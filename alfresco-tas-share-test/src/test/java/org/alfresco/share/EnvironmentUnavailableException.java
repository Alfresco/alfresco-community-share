package org.alfresco.share;

/**
 * Thrown when the system under test (e.g. Share) is not reachable/healthy. Tests failing with this exception are
 * not retried by {@link RetryAnalyzer}, because a re-run cannot succeed until the environment recovers.
 */
public class EnvironmentUnavailableException extends RuntimeException
{
    public EnvironmentUnavailableException(String message, Throwable cause)
    {
        super(message, cause);
    }
}
