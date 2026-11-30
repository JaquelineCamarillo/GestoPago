package com.proyecto.servicios.model.pagos;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

/** Datos minimos del cliente autenticado y su cuenta para mostrar en la app. */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PerfilClienteResponse {

    private Integer clienteId;
    private String nombreCompleto;
    private String correoElectronico;
    private String numeroCuenta;
    private String estatusCuenta;
    private BigDecimal saldoDisponible;
    private BigDecimal saldoRetenido;
}
