package com.proyecto.servicios.client;

import com.proyecto.servicios.exception.gestopago.GestoPagoAuthenticationException;
import com.proyecto.servicios.exception.gestopago.GestoPagoAuthenticationException.Motivo;
import com.proyecto.servicios.exception.gestopago.GestoPagoBadResponseException;
import com.proyecto.servicios.exception.gestopago.GestoPagoCommunicationException;
import com.proyecto.servicios.exception.gestopago.GestoPagoTimeoutException;
import feign.FeignException;
import feign.Request;
import feign.Response;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.Collections;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

class GestoPagoFeignErrorDecoderTest {

    private final GestoPagoFeignErrorDecoder decoder = new GestoPagoFeignErrorDecoder();

    private Response respuesta(int estatus, String cuerpo) {
        Map<String, Collection<String>> cabeceras = Collections.emptyMap();
        Request request = Request.create(Request.HttpMethod.POST, "http://localhost/x", cabeceras, null,
                StandardCharsets.UTF_8, null);
        Response.Builder builder = Response.builder()
                .status(estatus)
                .reason("motivo")
                .request(request)
                .headers(cabeceras);
        if (cuerpo != null) {
            builder.body(cuerpo, StandardCharsets.UTF_8);
        }
        return builder.build();
    }

    private Motivo motivoDe(int estatus, String cuerpo) {
        Exception ex = decoder.decode("metodo", respuesta(estatus, cuerpo));
        GestoPagoAuthenticationException auth = assertInstanceOf(GestoPagoAuthenticationException.class, ex);
        return auth.getMotivo();
    }

    @Test
    void estatus401o403_tokenExpirado() {
        assertEquals(Motivo.TOKEN_EXPIRADO, motivoDe(401, "{\"error\":\"TOKEN EXPIRED\"}"));
        assertEquals(Motivo.TOKEN_EXPIRADO, motivoDe(403, "{\"message\":\"El token expiro\"}"));
    }

    @Test
    void estatus401_infiereElMotivoDeLasCredenciales() {
        assertEquals(Motivo.PASSWORD_INVALIDO, motivoDe(401, "{\"message\":\"Password incorrecto\"}"));
        assertEquals(Motivo.PASSWORD_INVALIDO, motivoDe(401, "{\"mensaje\":\"Contrasena invalida\"}"));
        assertEquals(Motivo.DISPOSITIVO_INVALIDO, motivoDe(401, "{\"message\":\"Dispositivo no registrado\"}"));
        assertEquals(Motivo.DISPOSITIVO_INVALIDO, motivoDe(401, "{\"message\":\"Unknown device\"}"));
        assertEquals(Motivo.USUARIO_O_DISTRIBUIDOR_INVALIDO, motivoDe(401, "{\"message\":\"Distribuidor invalido\"}"));
        assertEquals(Motivo.USUARIO_O_DISTRIBUIDOR_INVALIDO, motivoDe(403, "{\"message\":\"bad user\"}"));
        assertEquals(Motivo.DESCONOCIDO, motivoDe(401, "{\"message\":\"algo raro\"}"));
        assertEquals(Motivo.DESCONOCIDO, motivoDe(401, null));
        assertEquals(Motivo.DESCONOCIDO, motivoDe(401, "{\"otro\":\"campo\"}"));
    }

    @Test
    void estatusDeTimeout() {
        assertInstanceOf(GestoPagoTimeoutException.class, decoder.decode("m", respuesta(408, null)));
        assertInstanceOf(GestoPagoTimeoutException.class, decoder.decode("m", respuesta(504, null)));
    }

    @Test
    void estatus5xx_esErrorDeComunicacion() {
        assertInstanceOf(GestoPagoCommunicationException.class, decoder.decode("m", respuesta(500, null)));
        assertInstanceOf(GestoPagoCommunicationException.class, decoder.decode("m", respuesta(503, "caido")));
    }

    @Test
    void estatus4xx_usaElMensajeDelProveedor() {
        Exception conMensaje = decoder.decode("m", respuesta(400, "{\"message\":\"Dato invalido\"}"));
        assertEquals("Dato invalido", assertInstanceOf(GestoPagoBadResponseException.class, conMensaje).getMessage());

        Exception sinCuerpo = decoder.decode("m", respuesta(404, null));
        assertEquals("GestoPago rechazo la solicitud (HTTP 404)", sinCuerpo.getMessage());

        Exception cuerpoVacio = decoder.decode("m", respuesta(400, "   "));
        assertEquals("GestoPago rechazo la solicitud (HTTP 400)", cuerpoVacio.getMessage());
    }

    @Test
    void estatus4xx_cuerpoQueNoEsJson_seUsaTalCual_yTruncadoA200() {
        Exception plano = decoder.decode("m", respuesta(400, "texto plano"));
        assertEquals("texto plano", plano.getMessage());

        String largo = "x".repeat(500);
        Exception truncado = decoder.decode("m", respuesta(400, largo));
        assertEquals(200, truncado.getMessage().length());
    }

    @Test
    void estatusSinError_loResuelveElDecodificadorPorDefecto() {
        Exception ex = decoder.decode("m", respuesta(302, null));
        assertInstanceOf(FeignException.class, ex);
    }
}