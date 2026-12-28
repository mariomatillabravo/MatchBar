package com.matchbar.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Activa las tareas periódicas ({@code @Scheduled}). Al añadir una, revisar
 * spring.task.scheduling.pool.size: cada una necesita su hilo.
 */
@Configuration
@EnableScheduling
public class SchedulingConfig {}
