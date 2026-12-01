package com.proyecto.servicios.model;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Solicitud para validar un código OTP de 6 dígitos enviado al correo electrónico. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class VerificarCodigoCorreoRequest {

    @NotBlank(message = "El correo electronico es obligatorio")
    @Email(message = "El formato del correo electronico no es valido")
    @Size(max = 100, message = "El correo electronico no puede exceder 100 caracteres")
    private String correoElectronico;

    @NotBlank(message = "El codigo de verificacion es obligatorio")
    @Pattern(regexp = "^\\d{6}$", message = "El codigo debe tener exactamente 6 digitos numericos")
    private String codigo;
}
