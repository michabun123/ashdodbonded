package com.mnjlabs.sclad.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.boot.web.server.MimeMappings;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.boot.web.server.WebServerFactoryCustomizer;
import org.springframework.boot.web.servlet.server.ConfigurableServletWebServerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.filter.ShallowEtagHeaderFilter;

import java.io.IOException;
import java.util.Set;

/**
 * PWA plumbing:
 * <ul>
 *   <li>serve {@code .webmanifest} as {@code application/manifest+json};</li>
 *   <li>never let browsers/CDNs cache the service worker, the manifest or the shell HTML, so a new
 *       release reaches installed apps on the next visit (the service worker does the offline caching);</li>
 *   <li>validate the static files by a hash of their content (ETag). Their Last-Modified date cannot be used:
 *       the container image stamps every file with 1970-01-01, so "modified since?" always answered 304 and
 *       phones kept the old page next to the new scripts ({@code spring.web.resources.cache.use-last-modified=false}).</li>
 * </ul>
 */
@Configuration
public class PwaConfig {

    private static final Set<String> NO_CACHE = Set.of("/", "/index.html", "/sw.js", "/manifest.webmanifest");

    @Bean
    public WebServerFactoryCustomizer<ConfigurableServletWebServerFactory> manifestMimeType() {
        return factory -> {
            MimeMappings mappings = new MimeMappings(MimeMappings.DEFAULT);
            mappings.add("webmanifest", "application/manifest+json");
            factory.setMimeMappings(mappings);
        };
    }

    /** Content-hash ETags for the app shell only (the API sets its own caching). */
    @Bean
    public FilterRegistrationBean<ShallowEtagHeaderFilter> shellEtagFilter() {
        FilterRegistrationBean<ShallowEtagHeaderFilter> reg = new FilterRegistrationBean<>(new ShallowEtagHeaderFilter());
        reg.addUrlPatterns("/", "/index.html", "/sw.js", "/manifest.webmanifest", "/theme-init.js");
        reg.setName("shellEtagFilter");
        return reg;
    }

    @Bean
    public OncePerRequestFilter pwaNoCacheFilter() {
        return new OncePerRequestFilter() {
            @Override
            protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
                    throws ServletException, IOException {
                if (NO_CACHE.contains(req.getRequestURI())) {
                    res.setHeader("Cache-Control", "no-cache");
                }
                if (req.getRequestURI().startsWith("/assets/")) {        // the file name contains a hash of the content
                    res.setHeader("Cache-Control", "public, max-age=31536000, immutable");
                }
                if ("/sw.js".equals(req.getRequestURI())) {
                    res.setHeader("Service-Worker-Allowed", "/");
                }
                chain.doFilter(req, res);
            }
        };
    }
}
