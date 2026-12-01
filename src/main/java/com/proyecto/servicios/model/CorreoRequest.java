package com.proyecto.servicios.model;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Solicitud con correo electrónico para envío de código de verificación o acceso 2FA. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class CorreoRequest {

    @NotBlank(message = "El correo electronico es obligatorio")
    @Email(message = "El formato del correo electronico no es valido")
    @Size(max = 100, message = "El correo electronico no puede exceder 100 caracteres")
    private String correoElectronico;
}
