package com.proyecto.servicios.model.pagos;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.proyecto.servicios.enums.TipoPago;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

/** Resultado de validar una referencia (o telefono) antes de pagar. No crea ni cobra ningun pago. */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ValidacionReferenciaResponse {

    private boolean valida;
    private TipoPago tipoPago;
    private Integer idServicio;
    private Integer idProd;
    private String nombreServicio;
    private String nombreProducto;
    private String tipoReferencia;
    private String leyenda;
    private String referencia;
    private String telefono;
    private BigDecimal monto;
    private String numeroCuenta;
    private BigDecimal saldoDisponible;
}
