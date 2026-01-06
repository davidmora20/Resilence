package co.pragma.api;

import co.pragma.api.dto.Response;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.server.ServerRequest;
import org.springframework.web.reactive.function.server.ServerResponse;
import reactor.core.publisher.Mono;

import java.util.Random;

@Component
@RequiredArgsConstructor
public class Handler {

    private static final Random random = new Random();
    private static final int ERROR_THRESHOLD = 50;

    public Mono<ServerResponse> roulette(ServerRequest request) {
        int resultado = random.nextInt(100);

        if (resultado < ERROR_THRESHOLD) {
            return ServerResponse.status(500)
                    .bodyValue(Response.builder()
                            .message("Ruleta perdida! Número: " + resultado).build());
        } else {
            return ServerResponse.ok()
                    .bodyValue(Response.builder()
                            .message("Ruleta ganada! Número: " + resultado).build());
        }
    }

}
