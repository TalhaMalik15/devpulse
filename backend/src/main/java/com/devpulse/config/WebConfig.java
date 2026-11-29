package com.devpulse.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.http.CacheControl;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.time.Duration;

/**
 * Serving the built dashboard.
 *
 * Spring Boot already serves everything in src/main/resources/static, and index.html at "/".
 * This only adds the caching rule for /assets: Vite puts a content hash in every asset's file
 * name (index-3f9a1c.js), so a file with a given name never changes. Browsers may keep it for a
 * year and skip re-downloading it; a new build simply produces new names.
 */
@Configuration
public class WebConfig implements WebMvcConfigurer {

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler("/assets/**")
                .addResourceLocations("classpath:/static/assets/")
                .setCacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable());
    }
}
