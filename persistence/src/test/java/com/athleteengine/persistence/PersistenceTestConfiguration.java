package com.athleteengine.persistence;

import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/** The configuration repository tests boot: a real PostgreSQL migrated by Flyway. */
@SpringBootConfiguration(proxyBeanMethods = false)
class PersistenceTestConfiguration {

  @Bean
  @ServiceConnection
  PostgreSQLContainer postgres() {
    return new PostgreSQLContainer(DockerImageName.parse("postgres:18-alpine"));
  }
}
