package com.example.finanzas.dto.prestamo;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

public record RepartirGastoDTO(@NotEmpty @Size(max = 30) List<@Valid PersonaDebeDTO> personas) {
}
