package co.pragma.model.resilience.gateways;

import co.pragma.model.resilience.Resilience;
import reactor.core.publisher.Mono;

public interface ResilienceRepository {
    Mono<Resilience> getRoulette();
}
