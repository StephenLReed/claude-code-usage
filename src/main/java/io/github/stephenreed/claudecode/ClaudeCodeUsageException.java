package io.github.stephenreed.claudecode;

/**
 * Exception thrown when Claude Code usage retrieval fails.
 *
 * <p>This exception is thrown in the following scenarios:
 * <ul>
 *   <li>The Claude Code credentials file is not found</li>
 *   <li>The credentials file is malformed or missing required fields</li>
 *   <li>The Anthropic API request fails</li>
 *   <li>The API returns a non-200 status code</li>
 * </ul>
 *
 * @author Stephen L. Reed
 * @version 1.0.0
 * @since 2025-01-05
 */
public class ClaudeCodeUsageException extends Exception {

  private static final long serialVersionUID = 1L;

  /**
   * Constructs a new exception with the specified detail message.
   *
   * @param message the detail message
   */
  public ClaudeCodeUsageException(final String message) {
    super(message);
  }

  /**
   * Constructs a new exception with the specified detail message and cause.
   *
   * @param message the detail message
   * @param cause   the cause of this exception
   */
  public ClaudeCodeUsageException(final String message, final Throwable cause) {
    super(message, cause);
  }
}
