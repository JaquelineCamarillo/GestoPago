package com.proyecto.servicios.client;

import com.proyecto.servicios.exception.gestopago.GestoPagoAuthenticationException;
import com.proyecto.servicios.exception.gestopago.GestoPagoAuthenticationException.Motivo;
import com.proyecto.servicios.exception.gestopago.GestoPagoCommunicationException;
import com.proyecto.servicios.exception.gestopago.GestoPagoTimeoutException;
import com.proyecto.servicios.model.gestopago.GestoPagoSendTxMensajeXml;
import com.proyecto.servicios.model.gestopago.GestoPagoSendTxPayload;
import com.proyecto.servicios.model.gestopago.GestoPagoSendTxXmlResponse;
import com.proyecto.servicios.model.gestopago.ResultadoProveedorPago;
import com.proyecto.servicios.model.gestopago.ResultadoProveedorPago.EstadoResultado;
import com.proyecto.servicios.service.GestoPagoTokenService;
import com.proyecto.servicios.util.GestoPagoAesCipher;
import feign.Request;
import feign.RetryableException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.math.BigDecimal;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ProveedorPagoGestoPagoRealTest {

    @Mock
    private GestoPagoTxClient txClient;
    @Mock
    private GestoPagoTokenService tokenService;
    @Mock
    private GestoPagoAesCipher aesCipher;

    private ProveedorPagoGestoPagoReal proveedor;
    private GestoPagoSendTxPayload payload;

    @BeforeEach
    void preparar() {
        proveedor = new ProveedorPagoGestoPagoReal(txClient, tokenService, aesCipher);
        payload = GestoPagoSendTxPayload.builder()
                .idProducto(1).idServicio(2).telefono("5512345678")
                .montoPago(new BigDecimal("50")).upc("UPC1").build();
        when(aesCipher.cifrarPayload(payload)).thenReturn("firmado");
        when(tokenService.obtenerTokenBearer()).thenReturn("tok");
    }

    private GestoPagoSendTxXmlResponse xml(String codigo, String texto) {
        GestoPagoSendTxMensajeXml mensaje = new GestoPagoSendTxMensajeXml();
        mensaje.setCodigo(codigo);
        mensaje.setTexto(texto);
        mensaje.setPin("1234");
        mensaje.setLegend("leyenda");
        GestoPagoSendTxXmlResponse respuesta = new GestoPagoSendTxXmlResponse();
        respuesta.setMensaje(mensaje);
        respuesta.setIdTx("TX1");
        respuesta.setNumAutorizacion("AUT1");
        return respuesta;
    }

    private void sendTxResponde(GestoPagoSendTxXmlResponse respuesta) {
        when(txClient.sendTx(eq("Bearer tok"), anyString(), eq("firmado"))).thenReturn(respuesta);
    }

    private void confirmTxResponde(GestoPagoSendTxXmlResponse respuesta) {
        when(txClient.confirmTx(eq("Bearer tok"), anyString(), eq("firmado"))).thenReturn(respuesta);
    }

    // ------------------------------------------------------------- sendTx

    @Test
    void enviar_codigo01_esExito() {
        sendTxResponde(xml(" 01 ", " Operacion realizada "));

        ResultadoProveedorPago r = proveedor.enviarTransaccion(payload);

        assertEquals(EstadoResultado.EXITO, r.getEstado());
        assertEquals("01", r.getCodigoProveedor());
        assertEquals("Operacion realizada", r.getMensajeProveedor());
        assertEquals("TX1", r.getIdTx());
        assertEquals("AUT1", r.getNumAutorizacion());
        assertEquals("1234", r.getPin());
        assertEquals("leyenda", r.getLegend());
    }

    @Test
    void enviar_codigo82_requiereConciliacion() {
        sendTxResponde(xml("82", "timeout"));
        assertEquals(EstadoResultado.REQUIERE_CONCILIACION, proveedor.enviarTransaccion(payload).getEstado());
    }

    @Test
    void enviar_otroCodigo_esRechazoDefinitivo_yTextoNuloUsaMensajePorDefecto() {
        sendTxResponde(xml("02", null));

        ResultadoProveedorPago r = proveedor.enviarTransaccion(payload);

        assertEquals(EstadoResultado.RECHAZO_DEFINITIVO, r.getEstado());
        assertEquals("Sin mensaje del proveedor", r.getMensajeProveedor());
    }

    @Test
    void enviar_respuestaVaciaOIncompleta_requiereConciliacion() {
        sendTxResponde(null);
        assertEquals("SIN_CODIGO", proveedor.enviarTransaccion(payload).getCodigoProveedor());

        sendTxResponde(new GestoPagoSendTxXmlResponse());
        assertEquals("SIN_CODIGO", proveedor.enviarTransaccion(payload).getCodigoProveedor());

        sendTxResponde(xml(null, "x"));
        assertEquals(EstadoResultado.REQUIERE_CONCILIACION, proveedor.enviarTransaccion(payload).getEstado());
    }

    @Test
    void enviar_timeout_requiereConciliacion() {
        when(txClient.sendTx(anyString(), anyString(), anyString()))
                .thenThrow(new GestoPagoTimeoutException("tardo", null));

        ResultadoProveedorPago r = proveedor.enviarTransaccion(payload);

        assertEquals(EstadoResultado.REQUIERE_CONCILIACION, r.getEstado());
        assertEquals("82", r.getCodigoProveedor());
    }

    @Test
    void enviar_retryableException_requiereConciliacion() {
        Request request = Request.create(Request.HttpMethod.POST, "http://localhost/x", Map.of(), null,
                StandardCharsets.UTF_8, null);
        when(txClient.sendTx(anyString(), anyString(), anyString())).thenThrow(
                new RetryableException(500, "reintentable", Request.HttpMethod.POST,
                        new RuntimeException(), (Long) null, request));

        assertEquals("82", proveedor.enviarTransaccion(payload).getCodigoProveedor());
    }

    @Test
    void enviar_errorDeComunicacion_requiereConciliacion() {
        when(txClient.sendTx(anyString(), anyString(), anyString()))
                .thenThrow(new GestoPagoCommunicationException("caido", null));

        assertEquals("HTTP_5XX", proveedor.enviarTransaccion(payload).getCodigoProveedor());
    }

    @Test
    void enviar_errorDeAutenticacion_devuelveRechazoDefinitivo() {
        when(txClient.sendTx(anyString(), anyString(), anyString()))
                .thenThrow(new GestoPagoAuthenticationException(Motivo.PASSWORD_INVALIDO));

        ResultadoProveedorPago r = proveedor.enviarTransaccion(payload);
        assertEquals(EstadoResultado.RECHAZO_DEFINITIVO, r.getEstado());
        assertEquals("AUTH_ERROR", r.getCodigoProveedor());
    }

    @Test
    void enviar_causaDeTimeoutDeRed_requiereConciliacion() {
        when(txClient.sendTx(anyString(), anyString(), anyString()))
                .thenThrow(new RuntimeException("envoltorio", new SocketTimeoutException("lento")));

        assertEquals("82", proveedor.enviarTransaccion(payload).getCodigoProveedor());
    }

    @Test
    void enviar_errorInesperado_requiereConciliacion() {
        when(txClient.sendTx(anyString(), anyString(), anyString())).thenThrow(new RuntimeException("raro"));

        assertEquals("ERROR_RED", proveedor.enviarTransaccion(payload).getCodigoProveedor());
    }

    @Test
    void enviar_tokenExpirado_renuevaYReintentaUnaVez() {
        when(tokenService.obtenerTokenBearer()).thenReturn("viejo", "nuevo");
        when(txClient.sendTx(eq("Bearer viejo"), anyString(), eq("firmado")))
                .thenThrow(new GestoPagoAuthenticationException(Motivo.TOKEN_EXPIRADO));
        when(txClient.sendTx(eq("Bearer nuevo"), anyString(), eq("firmado"))).thenReturn(xml("01", "ok"));

        ResultadoProveedorPago r = proveedor.enviarTransaccion(payload);

        assertEquals(EstadoResultado.EXITO, r.getEstado());
        verify(tokenService).renovarToken();
    }

    // ---------------------------------------------------------- confirmTx

    @Test
    void confirmar_codigo06_yCodigo01_sonExito() {
        confirmTxResponde(xml("06", "aplicada"));
        ResultadoProveedorPago r = proveedor.confirmarTransaccion(payload);
        assertEquals(EstadoResultado.EXITO, r.getEstado());
        assertEquals("TX1", r.getIdTx());

        confirmTxResponde(xml("01", "ok"));
        assertEquals(EstadoResultado.EXITO, proveedor.confirmarTransaccion(payload).getEstado());
    }

    @Test
    void confirmar_idTxDentroDelMensaje_tienePrioridad() {
        GestoPagoSendTxXmlResponse respuesta = xml("06", "aplicada");
        respuesta.getMensaje().setIdTx("TX-MSG");
        confirmTxResponde(respuesta);

        assertEquals("TX-MSG", proveedor.confirmarTransaccion(payload).getIdTx());
    }

    @Test
    void confirmar_codigo70_esRechazoDefinitivo() {
        confirmTxResponde(xml("70", null));

        ResultadoProveedorPago r = proveedor.confirmarTransaccion(payload);

        assertEquals(EstadoResultado.RECHAZO_DEFINITIVO, r.getEstado());
        assertEquals("Sin mensaje del proveedor", r.getMensajeProveedor());
    }

    @Test
    void confirmar_otroCodigo_requiereConciliacion() {
        confirmTxResponde(xml("99", "pendiente"));
        assertEquals(EstadoResultado.REQUIERE_CONCILIACION, proveedor.confirmarTransaccion(payload).getEstado());
    }

    @Test
    void confirmar_respuestaVacia_requiereConciliacion() {
        confirmTxResponde(null);
        assertEquals("SIN_CODIGO", proveedor.confirmarTransaccion(payload).getCodigoProveedor());
    }

    @Test
    void confirmar_conError_quedaPendiente() {
        when(txClient.confirmTx(anyString(), anyString(), anyString())).thenThrow(new RuntimeException("caido"));

        ResultadoProveedorPago r = proveedor.confirmarTransaccion(payload);

        assertEquals(EstadoResultado.REQUIERE_CONCILIACION, r.getEstado());
        assertEquals("PENDIENTE", r.getCodigoProveedor());
    }
}