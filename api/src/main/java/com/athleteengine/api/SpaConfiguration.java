package com.athleteengine.api;

import java.io.IOException;
import org.jspecify.annotations.Nullable;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.resource.PathResourceResolver;

/**
 * Serves the SPA packaged by {@code :frontend} at /app/ (ADR 0009), where the root leads. A path
 * that names no file gets the SPA's shell, so the SPA routes deep links itself; a missing file
 * stays a 404.
 */
@Configuration(proxyBeanMethods = false)
class SpaConfiguration implements WebMvcConfigurer {

  private static final String SPA = "classpath:/static/app/";

  @Override
  public void addViewControllers(ViewControllerRegistry registry) {
    registry.addRedirectViewController("/", "/app/");
    registry.addRedirectViewController("/app", "/app/");
    // The resource handler ignores an empty path, so the shell at /app/ is forwarded explicitly.
    registry.addViewController("/app/").setViewName("forward:/app/index.html");
  }

  @Override
  public void addResourceHandlers(ResourceHandlerRegistry registry) {
    registry
        .addResourceHandler("/app/**")
        .addResourceLocations(SPA)
        .resourceChain(true)
        .addResolver(new ShellFallbackResolver());
  }

  private static final class ShellFallbackResolver extends PathResourceResolver {
    @Override
    protected @Nullable Resource getResource(String resourcePath, Resource location)
        throws IOException {
      Resource file = location.createRelative(resourcePath);
      if (file.exists() && file.isReadable() && checkResource(file, location)) {
        return file;
      }
      String name = resourcePath.substring(resourcePath.lastIndexOf('/') + 1);
      return name.contains(".") ? null : location.createRelative("index.html");
    }
  }
}
