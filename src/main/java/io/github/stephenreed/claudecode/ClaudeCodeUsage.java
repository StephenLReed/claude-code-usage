package io.github.stephenreed.claudecode;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Utility for retrieving Claude Code OAuth usage statistics from the Anthropic API.
 *
 * <p>This class reads the OAuth access token from the local Claude Code credentials file
 * and queries the Anthropic usage endpoint to retrieve subscription utilization data.
 *
 * <p>The usage response includes:
 * <ul>
 *   <li><strong>five_hour</strong> - 5-hour rolling window utilization</li>
 *   <li><strong>seven_day</strong> - 7-day rolling window utilization</li>
 *   <li><strong>seven_day_sonnet</strong> - Sonnet-specific 7-day utilization</li>
 *   <li><strong>seven_day_opus</strong> - Opus-specific 7-day utilization (if applicable)</li>
 *   <li><strong>extra_usage</strong> - Extra usage/overage information</li>
 * </ul>
 *
 * <p><strong>Usage:</strong>
 * <pre>
 * // As a library
 * JsonNode usage = ClaudeCodeUsage.getClaudeCodeUsage();
 * double fiveHourUtil = usage.path("five_hour").path("utilization").asDouble();
 *
 * // As a command-line tool
 * java -jar claude-code-usage.jar
 * </pre>
 *
 * @author Stephen L. Reed
 * @version 1.0.0
 * @since 2025-01-05
 */
public class ClaudeCodeUsage {

  private static final Logger LOGGER = LoggerFactory.getLogger(ClaudeCodeUsage.class);

  /**
   * Jackson ObjectMapper for JSON parsing and pretty-printing.
   */
  private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper()
      .enable(SerializationFeature.INDENT_OUTPUT);

  /**
   * Path to the Claude Code credentials file containing OAuth tokens.
   * Uses the user's home directory via system property.
   */
  private static final Path CREDENTIALS_FILE_PATH = Path.of(
      System.getProperty("user.home"),
      ".claude",
      ".credentials.json");

  /**
   * Anthropic API endpoint for OAuth usage statistics.
   */
  private static final String USAGE_API_ENDPOINT = "https://api.anthropic.com/api/oauth/usage";

  /**
   * User-Agent header value matching Claude Code CLI.
   */
  private static final String USER_AGENT = "claude-code/2.0.31";

  /**
   * Required beta header for OAuth API access.
   */
  private static final String ANTHROPIC_BETA_HEADER = "oauth-2025-04-20";

  /**
   * HTTP request timeout in seconds.
   */
  private static final int REQUEST_TIMEOUT_SECONDS = 30;

  /**
   * Shared HTTP client instance (thread-safe).
   */
  private static final HttpClient HTTP_CLIENT = HttpClient.newBuilder()
      .connectTimeout(Duration.ofSeconds(10))
      .build();

  /**
   * Demonstrates this utility by printing current usage statistics to stdout.
   *
   * <p>Exit codes:
   * <ul>
   *   <li>0 - Success</li>
   *   <li>1 - Error retrieving usage</li>
   * </ul>
   *
   * @param args command line arguments (unused)
   */
  public static void main(final String[] args) {
    try {
      final JsonNode usage = getClaudeCodeUsage();
      System.out.println("Claude Code Usage Statistics:");
      System.out.println(OBJECT_MAPPER.writeValueAsString(usage));
      System.exit(0);
    } catch (final Exception e) {
      System.err.println("Failed to retrieve usage: " + e.getMessage());
      e.printStackTrace();
      System.exit(1);
    }
  }

  /**
   * Prevents instantiation of this utility class.
   */
  private ClaudeCodeUsage() {
    throw new AssertionError("ClaudeCodeUsage is a utility class and should not be instantiated");
  }

  /**
   * Retrieves the current Claude Code usage statistics from the Anthropic API.
   *
   * <p>This method reads the OAuth access token from the local credentials file,
   * then makes an authenticated GET request to the Anthropic usage endpoint.
   *
   * <p>Example response structure:
   * <pre>
   * {
   *   "five_hour": {
   *     "utilization": 0.15,
   *     "resets_at": "2025-01-05T17:00:00Z"
   *   },
   *   "seven_day": {
   *     "utilization": 0.42,
   *     "resets_at": "2025-01-12T00:00:00Z"
   *   },
   *   "seven_day_sonnet": {
   *     "utilization": 0.38,
   *     "resets_at": "2025-01-12T00:00:00Z"
   *   },
   *   "extra_usage": {
   *     "enabled": false,
   *     "used": 0
   *   }
   * }
   * </pre>
   *
   * @return JsonNode containing usage data with utilization percentages and reset times
   * @throws ClaudeCodeUsageException if the credentials file cannot be read, the token is missing,
   *                                  or the API request fails
   */
  public static JsonNode getClaudeCodeUsage() throws ClaudeCodeUsageException {
    LOGGER.debug("Retrieving Claude Code usage statistics");

    // Extract OAuth access token from credentials file
    final String accessToken = extractAccessToken();

    // Build HTTP GET request with required headers
    final HttpRequest request = HttpRequest.newBuilder()
        .uri(URI.create(USAGE_API_ENDPOINT))
        .header("Accept", "application/json")
        .header("Content-Type", "application/json")
        .header("User-Agent", USER_AGENT)
        .header("Authorization", "Bearer " + accessToken)
        .header("anthropic-beta", ANTHROPIC_BETA_HEADER)
        .GET()
        .timeout(Duration.ofSeconds(REQUEST_TIMEOUT_SECONDS))
        .build();

    LOGGER.debug("Sending usage request to {}", USAGE_API_ENDPOINT);

    try {
      // Execute request and handle response
      final HttpResponse<String> response = HTTP_CLIENT.send(
          request,
          HttpResponse.BodyHandlers.ofString());

      final int statusCode = response.statusCode();
      final String responseBody = response.body();

      if (statusCode != 200) {
        final String errorMessage = String.format(
            "Usage API request failed with status %d: %s",
            statusCode,
            responseBody);
        LOGGER.error(errorMessage);
        throw new ClaudeCodeUsageException(errorMessage);
      }

      // Parse response body as JSON
      final JsonNode usageData = OBJECT_MAPPER.readTree(responseBody);
      LOGGER.debug("Successfully retrieved usage data");

      return usageData;

    } catch (final ClaudeCodeUsageException e) {
      throw e;
    } catch (final Exception e) {
      throw new ClaudeCodeUsageException("Failed to retrieve usage data: " + e.getMessage(), e);
    }
  }

  /**
   * Gets the 5-hour rolling window utilization as a percentage (0.0 to 1.0).
   *
   * @return utilization percentage, or -1.0 if not available
   * @throws ClaudeCodeUsageException if usage data cannot be retrieved
   */
  public static double getFiveHourUtilization() throws ClaudeCodeUsageException {
    return getClaudeCodeUsage().path("five_hour").path("utilization").asDouble(-1.0);
  }

  /**
   * Gets the 7-day rolling window utilization as a percentage (0.0 to 1.0).
   *
   * @return utilization percentage, or -1.0 if not available
   * @throws ClaudeCodeUsageException if usage data cannot be retrieved
   */
  public static double getSevenDayUtilization() throws ClaudeCodeUsageException {
    return getClaudeCodeUsage().path("seven_day").path("utilization").asDouble(-1.0);
  }

  /**
   * Gets the path to the Claude Code credentials file.
   *
   * @return Path to the credentials file
   */
  public static Path getCredentialsFilePath() {
    return CREDENTIALS_FILE_PATH;
  }

  /**
   * Extracts the OAuth access token from the Claude credentials file.
   *
   * <p>The credentials file structure:
   * <pre>
   * {
   *   "claudeAiOauth": {
   *     "accessToken": "sk-ant-oat01-...",
   *     "refreshToken": "...",
   *     "expiresAt": 1766541788970
   *   }
   * }
   * </pre>
   *
   * @return the OAuth access token string
   * @throws ClaudeCodeUsageException if the file cannot be read or the token is not found
   */
  static String extractAccessToken() throws ClaudeCodeUsageException {
    // Verify file exists
    if (!Files.exists(CREDENTIALS_FILE_PATH)) {
      throw new ClaudeCodeUsageException(
          "Credentials file not found: " + CREDENTIALS_FILE_PATH +
          ". Ensure Claude Code is installed and you have authenticated.");
    }

    try {
      // Read file content
      final String content = Files.readString(CREDENTIALS_FILE_PATH, StandardCharsets.UTF_8);
      if (content == null || content.isBlank()) {
        throw new ClaudeCodeUsageException("Credentials file is empty");
      }

      // Parse JSON
      final JsonNode credentials = OBJECT_MAPPER.readTree(content);

      // Extract claudeAiOauth object
      final JsonNode oauthNode = credentials.path("claudeAiOauth");
      if (oauthNode.isMissingNode()) {
        throw new ClaudeCodeUsageException(
            "Credentials file missing 'claudeAiOauth' field. " +
            "Re-authenticate with Claude Code.");
      }

      // Extract accessToken
      final JsonNode tokenNode = oauthNode.path("accessToken");
      if (tokenNode.isMissingNode() || tokenNode.isNull()) {
        throw new ClaudeCodeUsageException(
            "OAuth credentials missing 'accessToken' field. " +
            "Re-authenticate with Claude Code.");
      }

      final String accessToken = tokenNode.asText();
      if (accessToken == null || accessToken.isBlank()) {
        throw new ClaudeCodeUsageException("accessToken value is empty");
      }

      return accessToken;

    } catch (final ClaudeCodeUsageException e) {
      throw e;
    } catch (final Exception e) {
      throw new ClaudeCodeUsageException(
          "Failed to read credentials file: " + e.getMessage(), e);
    }
  }
}
