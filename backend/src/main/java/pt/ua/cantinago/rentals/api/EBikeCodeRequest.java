package pt.ua.cantinago.rentals.api;

import jakarta.validation.constraints.NotBlank;

public record EBikeCodeRequest(@NotBlank String ebikeCode) {}
