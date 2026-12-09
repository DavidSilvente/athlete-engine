package com.athleteengine.web;

import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Serves the PWA manifest with the media type browsers expect; static resource handling would fall
 * back to application/octet-stream for the {@code .webmanifest} extension.
 */
@RestController
class PwaManifestController {

  private static final Resource MANIFEST = new ClassPathResource("pwa/manifest.webmanifest");

  @GetMapping(value = "/manifest.webmanifest", produces = "application/manifest+json")
  Resource manifest() {
    return MANIFEST;
  }
}
