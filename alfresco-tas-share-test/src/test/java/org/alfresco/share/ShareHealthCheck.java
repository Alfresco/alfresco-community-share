package org.alfresco.share;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

import lombok.extern.slf4j.Slf4j;

/**
 * Lightweight HTTP probe used to tell "Share is slow/flaky" apart from "Share is down", so that login can fail fast
 * instead of spending minutes in Selenium waits against a dead server.
 */
@Slf4j
final class ShareHealthCheck
{
    private static final Duration TIMEOUT = Duration.ofSeconds(10);
    private static final HttpClient HTTP_CLIENT = HttpClient.newBuilder()
        .connectTimeout(TIMEOUT)
        .followRedirects(HttpClient.Redirect.NORMAL)
        .build();

    private final String loginPageUrl;

    ShareHealthCheck(String shareUrl)
    {
        this.loginPageUrl = shareUrl.replaceAll("/+$", "") + "/page/type/login";
    }

    boolean isUnavailable()
    {
        try
        {
            HttpRequest request = HttpRequest.newBuilder(URI.create(loginPageUrl)).timeout(TIMEOUT).GET().build();
            int status = HTTP_CLIENT.send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
            if (status >= 400)
            {
                log.error("Share health check failed: GET {} returned HTTP {}", loginPageUrl, status);
                return true;
            }
            return false;
        }
        catch (InterruptedException e)
        {
            Thread.currentThread().interrupt();
            return true;
        }
        catch (IOException | RuntimeException e)
        {
            log.error("Share health check failed: GET {} -> {}", loginPageUrl, e.toString());
            return true;
        }
    }
}
