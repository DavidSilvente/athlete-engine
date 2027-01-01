package com.athleteengine.web;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Tells the signed-in Athlete that the application answers. */
@RestController
class StatusController {

  @GetMapping("/status")
  String status() {
    return "Engine ready.";
  }
}
