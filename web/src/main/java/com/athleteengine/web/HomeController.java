package com.athleteengine.web;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/** Home page of the PWA, linking to this week's Plan. */
@Controller
class HomeController {

  @GetMapping("/")
  String home() {
    return "home";
  }

  @GetMapping("/status")
  String status() {
    return "status";
  }
}
