package com.athleteengine;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** Entry point: wires engine, web and persistence adapters into one deployable app (ADR 0003). */
@SpringBootApplication
public class AthleteEngineApplication {

  public static void main(String[] args) {
    SpringApplication.run(AthleteEngineApplication.class, args);
  }
}
