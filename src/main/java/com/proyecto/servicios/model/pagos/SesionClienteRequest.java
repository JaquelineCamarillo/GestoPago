package com.proyecto.servicios.model.pagos;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Identifica al cliente autenticado (id + token de sesion). Se usa en historial y perfil. */
@Getter
@Setter
@NoArgsConstructor
public class SesionClienteRequest {

    @NotNull(message = "El id del cliente es obligatorio")
    @Positive(message = "El id del cliente debe ser un numero entero positivo")
    @Schema(example = "1")
    private Integer clienteId;

    @NotBlank(message = "El tokenSesion es obligatorio")
    @Pattern(regexp = "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$",
            message = "El tokenSesion debe tener formato UUID valido")
    @Schema(example = "550e8400-e29b-41d4-a716-446655440000", description = "Token de sesion activa del cliente")
    private String tokenSesion;
}
