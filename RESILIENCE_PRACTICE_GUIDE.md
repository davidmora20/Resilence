# 🛡️ Guía de Prácticas de Resiliencia

## 📋 Descripción del Proyecto

Este workspace contiene dos proyectos Spring Boot WebFlux que forman un ecosistema perfecto para practicar patrones de resiliencia:

- **resiliense-server** (Puerto 8081): Servidor que simula un servicio inestable mediante un endpoint de "ruleta" que falla aleatoriamente (~50% de las veces)
- **resiliense-client** (Puerto 8080): Cliente que consume el servidor y donde implementaremos los patrones de resiliencia

### Arquitectura Actual

```
┌─────────────────────┐         ┌─────────────────────┐
│  resiliense-client  │  HTTP   │  resiliense-server  │
│     (Puerto 8080)   │ ──────► │     (Puerto 8081)   │
│                     │         │                     │
│  - Circuit Breaker  │         │  - Endpoint Ruleta  │
│    (ya configurado) │         │    (50% errores)    │
└─────────────────────┘         └─────────────────────┘
```

---

## 🎯 Patrones de Resiliencia para Practicar

### 1. 🔴 Circuit Breaker (Disyuntor)

**Estado actual**: Ya implementado básicamente en `RestConsumer.java`

**¿Qué es?**
El Circuit Breaker evita que una aplicación realice repetidamente operaciones que probablemente fallarán. Tiene tres estados:
- **CLOSED**: Las llamadas fluyen normalmente
- **OPEN**: Las llamadas fallan inmediatamente sin ejecutar la operación
- **HALF_OPEN**: Se permite un número limitado de llamadas de prueba

**Configuración actual** (`application.yaml`):
```yaml
resilience4j:
  circuitbreaker:
    instances:
      testGet:
        failureRateThreshold: 50          # Abre el circuito si 50% de llamadas fallan
        slowCallRateThreshold: 50         # Abre si 50% de llamadas son lentas
        slowCallDurationThreshold: "2s"   # Define "lenta" como > 2 segundos
        permittedNumberOfCallsInHalfOpenState: 3  # Llamadas de prueba en HALF_OPEN
        slidingWindowSize: 10             # Ventana de 10 llamadas para calcular tasa
        minimumNumberOfCalls: 10          # Mínimo de llamadas antes de evaluar
        waitDurationInOpenState: "10s"    # Tiempo en estado OPEN antes de HALF_OPEN
```

**Ideas para practicar:**

1. **Agregar método fallback**:
   - Descomentar y completar el método `testGetOk` en `RestConsumer.java`
   - Implementar respuestas de caché o valores por defecto

2. **Experimentar con thresholds**:
   - Cambiar `failureRateThreshold` a 30 (más sensible) o 70 (más tolerante)
   - Modificar `slidingWindowSize` para evaluar más/menos llamadas
   - Ajustar `waitDurationInOpenState` para recuperación más rápida/lenta

3. **Monitoreo del Circuit Breaker**:
   - Acceder a `http://localhost:8080/actuator/health` para ver el estado
   - Agregar métricas personalizadas con Micrometer

---

### 2. ⏱️ Timeout

**¿Qué es?**
Limita el tiempo máximo de espera para una operación, evitando que recursos queden bloqueados indefinidamente.

**Cómo implementar:**

**Opción A: Configuración en WebClient** (ya existe parcialmente):
```yaml
adapter:
  restconsumer:
    timeout: 5000  # 5 segundos
```

**Opción B: Con Resilience4j TimeLimiter**:

1. Agregar al `application.yaml`:
```yaml
resilience4j:
  timelimiter:
    instances:
      testGet:
        timeoutDuration: "3s"
        cancelRunningFuture: true
```

2. Agregar anotación en `RestConsumer.java`:
```java
@TimeLimiter(name = "testGet")
@CircuitBreaker(name = "testGet")
public Mono<Resilience> getRoulette() {
    // ...
}
```

**Ideas para practicar:**

1. **Simular latencia en el servidor**:
   - Agregar `Thread.sleep()` o `Mono.delay()` en el Handler del servidor
   - Probar diferentes duraciones de timeout

2. **Combinar con Circuit Breaker**:
   - Configurar `slowCallDurationThreshold` menor que el timeout
   - Observar cómo las llamadas lentas afectan al circuit breaker

---

### 3. 🔄 Retry (Reintentos)

**¿Qué es?**
Reintenta automáticamente operaciones fallidas, útil para errores transitorios.

**Cómo implementar:**

1. Agregar dependencia (ya incluida con resilience4j-spring-boot3)

2. Configurar en `application.yaml`:
```yaml
resilience4j:
  retry:
    instances:
      testGet:
        maxAttempts: 3
        waitDuration: "500ms"
        enableExponentialBackoff: true
        exponentialBackoffMultiplier: 2
        retryExceptions:
          - org.springframework.web.reactive.function.client.WebClientResponseException$InternalServerError
        ignoreExceptions:
          - org.springframework.web.reactive.function.client.WebClientResponseException$BadRequest
```

3. Anotar método:
```java
@Retry(name = "testGet")
@CircuitBreaker(name = "testGet")
public Mono<Resilience> getRoulette() {
    // ...
}
```

**Ideas para practicar:**

1. **Backoff exponencial**:
   - Configurar tiempos de espera que aumentan entre reintentos
   - Observar el comportamiento en logs

2. **Jitter aleatorio**:
   - Agregar variación aleatoria al tiempo de espera
   - Evita que múltiples clientes reintenten simultáneamente

3. **Reintentos selectivos**:
   - Solo reintentar códigos de error específicos (500, 503)
   - No reintentar errores 400 (bad request)

---

### 4. 🚿 Bulkhead (Mamparos)

**¿Qué es?**
Aísla recursos para evitar que un fallo en cascada consuma todos los recursos del sistema.

**Tipos:**
- **Semaphore Bulkhead**: Limita llamadas concurrentes
- **ThreadPool Bulkhead**: Usa un pool de threads separado

**Cómo implementar:**

1. Configurar en `application.yaml`:
```yaml
resilience4j:
  bulkhead:
    instances:
      testGet:
        maxConcurrentCalls: 10
        maxWaitDuration: "500ms"
  
  # Alternativa con Thread Pool (para operaciones bloqueantes)
  thread-pool-bulkhead:
    instances:
      testGetPool:
        maxThreadPoolSize: 10
        coreThreadPoolSize: 5
        queueCapacity: 50
```

2. Anotar método:
```java
@Bulkhead(name = "testGet")
@CircuitBreaker(name = "testGet")
public Mono<Resilience> getRoulette() {
    // ...
}
```

**Ideas para practicar:**

1. **Prueba de carga**:
   - Enviar muchas peticiones concurrentes
   - Observar cómo el bulkhead rechaza exceso de carga

2. **Separar recursos por servicio**:
   - Crear diferentes bulkheads para diferentes endpoints
   - Aislar servicios críticos de no críticos

---

### 5. 📉 Rate Limiter (Limitador de Tasa)

**¿Qué es?**
Limita el número de llamadas que se pueden hacer en un período de tiempo.

**Cómo implementar:**

1. Configurar en `application.yaml`:
```yaml
resilience4j:
  ratelimiter:
    instances:
      testGet:
        limitForPeriod: 10          # 10 llamadas permitidas
        limitRefreshPeriod: "1s"    # por segundo
        timeoutDuration: "500ms"    # tiempo de espera si se excede
```

2. Anotar método:
```java
@RateLimiter(name = "testGet")
@CircuitBreaker(name = "testGet")
public Mono<Resilience> getRoulette() {
    // ...
}
```

**Ideas para practicar:**

1. **Rate limiting por usuario/cliente**:
   - Implementar diferentes límites por tipo de cliente
   - Usar headers o API keys para identificar

2. **Spike arrest**:
   - Limitar ráfagas repentinas de tráfico
   - Distribuir carga uniformemente

---

### 6. 💾 Cache (Caché)

**¿Qué es?**
Almacena respuestas para evitar llamadas repetidas al servicio downstream.

**Cómo implementar (con Spring Cache):**

1. Agregar dependencia en `build.gradle`:
```groovy
implementation 'org.springframework.boot:spring-boot-starter-cache'
```

2. Habilitar cache en `MainApplication.java`:
```java
@EnableCaching
@SpringBootApplication
public class MainApplication {
    // ...
}
```

3. Anotar método en el UseCase:
```java
@Cacheable(value = "roulette", key = "#root.methodName")
public Mono<Resilience> getRoulette() {
    return repository.getRoulette();
}
```

**Ideas para practicar:**

1. **Cache como fallback**:
   - Usar valor en cache cuando el servicio falla
   - Implementar patrón Cache-Aside

2. **TTL y evicción**:
   - Configurar tiempo de vida del cache
   - Implementar invalidación manual

---

### 7. 🛟 Fallback (Respaldo)

**¿Qué es?**
Proporciona una respuesta alternativa cuando el servicio principal falla.

**Cómo implementar:**

1. Agregar método fallback en `RestConsumer.java`:
```java
@CircuitBreaker(name = "testGet", fallbackMethod = "getRouletteFromCache")
public Mono<Resilience> getRoulette() {
    return client
            .get()
            .retrieve()
            .bodyToMono(Resilience.class);
}

// Fallback method - debe tener misma firma + Exception
public Mono<Resilience> getRouletteFromCache(Exception ex) {
    log.warn("Fallback activado debido a: {}", ex.getMessage());
    return Mono.just(Resilience.builder()
            .message("Servicio temporalmente no disponible. Intente más tarde.")
            .build());
}
```

**Ideas para practicar:**

1. **Fallback en cascada**:
   - Primero intentar cache local
   - Luego intentar servicio secundario
   - Finalmente retornar valor por defecto

2. **Fallback con datos parciales**:
   - Retornar información parcial disponible
   - Indicar al cliente qué datos son "degradados"

---

## 🔧 Ejercicios Prácticos Sugeridos

### Ejercicio 1: Configuración Básica de Resiliencia
**Objetivo**: Configurar Circuit Breaker + Retry + Timeout trabajando juntos

**Pasos**:
1. Configurar Retry con 3 intentos y backoff exponencial
2. Agregar TimeLimiter de 3 segundos
3. Mantener Circuit Breaker actual
4. El orden de las anotaciones importa: `@Retry → @CircuitBreaker → @TimeLimiter`

### Ejercicio 2: Simulación de Escenarios de Fallo
**Objetivo**: Modificar el servidor para simular diferentes tipos de fallos

**Ideas para el servidor**:
```java
// En Handler.java del servidor
public Mono<ServerResponse> roulette(ServerRequest request) {
    int scenario = random.nextInt(100);
    
    if (scenario < 20) {
        // 20% - Timeout (simula servicio lento)
        return Mono.delay(Duration.ofSeconds(5))
            .then(ServerResponse.ok().bodyValue(Response.builder()
                .message("Respuesta lenta").build()));
    } else if (scenario < 40) {
        // 20% - Error 500
        return ServerResponse.status(500)
            .bodyValue(Response.builder()
                .message("Error interno").build());
    } else if (scenario < 50) {
        // 10% - Error 503 Service Unavailable
        return ServerResponse.status(503)
            .bodyValue(Response.builder()
                .message("Servicio no disponible").build());
    } else {
        // 50% - Éxito
        return ServerResponse.ok()
            .bodyValue(Response.builder()
                .message("Operación exitosa").build());
    }
}
```

### Ejercicio 3: Dashboard de Monitoreo
**Objetivo**: Visualizar el estado de los patrones de resiliencia

**Pasos**:
1. Agregar endpoint de métricas de Actuator
2. Configurar exposición de métricas de Resilience4j
3. (Opcional) Integrar con Prometheus + Grafana

```yaml
management:
  endpoints:
    web:
      exposure:
        include: "health,prometheus,circuitbreakers,retries,ratelimiters"
  health:
    circuitbreakers:
      enabled: true
    ratelimiters:
      enabled: true
```

### Ejercicio 4: Patrón Saga Simplificado
**Objetivo**: Implementar compensación cuando una operación falla

**Pasos**:
1. Crear un flujo que llame a múltiples endpoints
2. Implementar lógica de compensación si uno falla
3. Usar eventos para notificar el estado

---

## 📊 Orden de Ejecución de Decoradores

Cuando combinas múltiples patrones, el orden importa:

```
Retry ( CircuitBreaker ( RateLimiter ( TimeLimiter ( Bulkhead ( Function ) ) ) ) )
```

**En código:**
```java
@Bulkhead(name = "backendA")
@TimeLimiter(name = "backendA")
@RateLimiter(name = "backendA")
@CircuitBreaker(name = "backendA", fallbackMethod = "fallback")
@Retry(name = "backendA")
public Mono<String> method() {
    // ...
}
```

---

## 🧪 Herramientas de Prueba Recomendadas

1. **Apache JMeter**: Para pruebas de carga
2. **k6**: Para pruebas de rendimiento modernas
3. **curl en loop**: Para pruebas rápidas
   ```bash
   for i in {1..100}; do curl http://localhost:8080/api/roulette; done
   ```
4. **Postman**: Para pruebas manuales y colecciones

---

## 📚 Recursos Adicionales

- [Documentación oficial Resilience4j](https://resilience4j.readme.io/)
- [Spring WebFlux + Resilience4j](https://docs.spring.io/spring-cloud-circuitbreaker/docs/current/reference/html/)
- [Patrones de Microservicios](https://microservices.io/patterns/reliability/circuit-breaker.html)
- [Release It! - Michael Nygard](https://pragprog.com/titles/mnee2/release-it-second-edition/)

---

## 🚀 Cómo Ejecutar

1. **Iniciar el servidor**:
   ```bash
   cd resiliense-server
   ./gradlew bootRun
   ```

2. **Iniciar el cliente** (en otra terminal):
   ```bash
   cd resiliense-client
   ./gradlew bootRun
   ```

3. **Probar**:
   ```bash
   curl http://localhost:8080/api/roulette
   ```

4. **Ver estado del Circuit Breaker**:
   ```bash
   curl http://localhost:8080/actuator/health
   ```

---

## 📝 Notas Importantes

- El servidor actual tiene una tasa de error del ~50%, ideal para probar Circuit Breaker
- Puedes modificar `ERROR_THRESHOLD` en el servidor para ajustar la tasa de fallos
- Los logs son tu mejor amigo - agrega logging para ver el comportamiento
- Recuerda que en programación reactiva (WebFlux), algunos patrones se comportan diferente

---

**¡Diviértete practicando resiliencia! 🎉**

