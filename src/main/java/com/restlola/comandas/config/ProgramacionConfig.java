package com.restlola.comandas.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Activa las tareas programadas (por ejemplo, el respaldo de cada noche). */
@Configuration
@EnableScheduling
public class ProgramacionConfig {
}
