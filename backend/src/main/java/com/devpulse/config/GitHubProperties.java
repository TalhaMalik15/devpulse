package com.devpulse.config;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * The github.* settings, bound from application.properties and the environment, and validated at
 * startup: an invalid value stops the app with a message naming the setting.
 *
 * @param apiBaseUrl GitHub's API address; the token is only ever sent here
 * @param token      optional personal access token (from GITHUB_TOKEN); never logged
 * @param maxPages   most pages fetched per issue or PR list (100 items and 1 request per page)
 */
@Validated
@ConfigurationProperties(prefix = "github")
public record GitHubProperties(
        @NotBlank @Pattern(regexp = "https?://\\S+", message = "must be an http(s) URL") String apiBaseUrl,
        String token,
        @DefaultValue("3") @Min(1) @Max(10) int maxPages) {

    /** Never print the token, even when this record is logged or shown in a debugger. */
    @Override
    public String toString() {
        return "GitHubProperties[apiBaseUrl=" + apiBaseUrl + ", token=" + (hasToken() ? "****" : "none")
                + ", maxPages=" + maxPages + "]";
    }

    public boolean hasToken() {
        return token != null && !token.isBlank();
    }
}
