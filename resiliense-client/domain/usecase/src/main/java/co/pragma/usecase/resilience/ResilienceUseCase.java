package co.pragma.usecase.resilience;

import co.pragma.model.resilience.Resilience;
import co.pragma.model.resilience.gateways.ResilienceRepository;
import lombok.RequiredArgsConstructor;
import reactor.core.publisher.Mono;

@RequiredArgsConstructor
public class ResilienceUseCase {

    private final ResilienceRepository repository;

    public Mono<Resilience> getRoulette(){
        return repository.getRoulette();
    }

}
