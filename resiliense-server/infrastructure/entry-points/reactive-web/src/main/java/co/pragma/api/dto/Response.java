package co.pragma.api.dto;

import lombok.Builder;

@Builder
public record Response (
    String message
) {
}
