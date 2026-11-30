package com.proyecto.servicios.model.gestopago;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
@AllArgsConstructor
@NoArgsConstructor
public class GestoPagoProductoResponse {
    private Integer idProducto;
    private Integer idServicio;
    private String nombreServicio;
    private String nombreProducto;
    private String precio;
    private Integer tipoFront;

    /** Categoria del servicio segun GestoPago (idCatTipoServicio). */
    private Integer idCatTipoServicio;

    /** Tipo de referencia que espera el servicio (tal como lo publica GestoPago). */
    private String tipoReferencia;

    /** Leyenda / instrucciones del servicio (donde encontrar la referencia, etc.). */
    private String leyenda;

    /** Ruta relativa del logotipo del proveedor, solo si existe un archivo para ese servicio. */
    private String logoUrl;

    public GestoPagoProductoResponse(Integer idProducto, Integer idServicio, String nombreServicio,
                                     String nombreProducto, String precio, Integer tipoFront) {
        this(idProducto, idServicio, nombreServicio, nombreProducto, precio, tipoFront, null, null, null, null);
    }
}