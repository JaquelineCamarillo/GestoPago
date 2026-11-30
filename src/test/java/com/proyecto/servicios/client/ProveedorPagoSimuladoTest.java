package com.proyecto.servicios.client;

import com.proyecto.servicios.model.gestopago.GestoPagoSendTxPayload;
import com.proyecto.servicios.model.gestopago.ResultadoProveedorPago;
import com.proyecto.servicios.model.gestopago.ResultadoProveedorPago.EstadoResultado;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class ProveedorPagoSimuladoTest {

    private final ProveedorPagoSimulado proveedor = new ProveedorPagoSimulado();

    private GestoPagoSendTxPayload payload(String telefono, String referencia) {
        return GestoPagoSendTxPayload.builder()
                .idProducto(1)
                .idServicio(2)
                .telefono(telefono)
                .referencia(referencia)
                .upc("UPC1")
                .build();
    }

    @Test
    void enviar_telefonoDeTimeout_requiereConciliacion() {
        ResultadoProveedorPago r = proveedor.enviarTransaccion(payload("9999999991", null));
        assertEquals(EstadoResultado.REQUIERE_CONCILIACION, r.getEstado());
        assertEquals("82", r.getCodigoProveedor());
    }

    @Test
    void enviar_referenciaTimeout_requiereConciliacion() {
        ResultadoProveedorPago r = proveedor.enviarTransaccion(payload(null, " timeout-1 "));
        assertEquals(EstadoResultado.REQUIERE_CONCILIACION, r.getEstado());
    }

    @Test
    void enviar_casosDeRechazo() {
        assertEquals(EstadoResultado.RECHAZO_DEFINITIVO,
                proveedor.enviarTransaccion(payload("6569153326", null)).getEstado());
        assertEquals(EstadoResultado.RECHAZO_DEFINITIVO,
                proveedor.enviarTransaccion(payload(null, "000000000")).getEstado());
        assertEquals(EstadoResultado.RECHAZO_DEFINITIVO,
                proveedor.enviarTransaccion(payload(null, "rechazo-x")).getEstado());
        ResultadoProveedorPago fail = proveedor.enviarTransaccion(payload(null, "FAIL01"));
        assertEquals(EstadoResultado.RECHAZO_DEFINITIVO, fail.getEstado());
        assertEquals("02", fail.getCodigoProveedor());
    }

    @Test
    void enviar_destinoNormal_esExitoso() {
        ResultadoProveedorPago r = proveedor.enviarTransaccion(payload("5512345678", null));
        assertEquals(EstadoResultado.EXITO, r.getEstado());
        assertEquals("01", r.getCodigoProveedor());
        assertNotNull(r.getIdTx());
        assertNotNull(r.getNumAutorizacion());
    }

    @Test
    void enviar_sinTelefonoNiReferencia_esExitoso() {
        assertEquals(EstadoResultado.EXITO, proveedor.enviarTransaccion(payload(null, null)).getEstado());
    }

    @Test
    void confirmar_terminaEn99_noFueAplicada() {
        ResultadoProveedorPago r = proveedor.confirmarTransaccion(payload("5500000099", null));
        assertEquals(EstadoResultado.RECHAZO_DEFINITIVO, r.getEstado());
        assertEquals("70", r.getCodigoProveedor());
    }

    @Test
    void confirmar_referenciaNoap_noFueAplicada() {
        assertEquals(EstadoResultado.RECHAZO_DEFINITIVO,
                proveedor.confirmarTransaccion(payload(null, "abc-noap")).getEstado());
    }

    @Test
    void confirmar_normal_fueAplicada() {
        ResultadoProveedorPago r = proveedor.confirmarTransaccion(payload("5512345678", null));
        assertEquals(EstadoResultado.EXITO, r.getEstado());
        assertEquals("06", r.getCodigoProveedor());
        assertEquals(EstadoResultado.EXITO, proveedor.confirmarTransaccion(payload(null, null)).getEstado());
    }
}