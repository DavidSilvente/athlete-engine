package com.athleteengine.web;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/** The engine check of the home page. */
@Controller
class HomeController {

  @GetMapping("/status")
  String status() {
    return "status";
  }
}
