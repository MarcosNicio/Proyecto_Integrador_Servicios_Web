package com.veterinaria.common.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

// Configuracion transversal para habilitar ejecucion asincrona (@Async)
// y tareas programadas (@Scheduled) utilizadas por el modulo de notificaciones.
@Configuration
@EnableAsync
@EnableScheduling
public class AsyncConfig {
}
