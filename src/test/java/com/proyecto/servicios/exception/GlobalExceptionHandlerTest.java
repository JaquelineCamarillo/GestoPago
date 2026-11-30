package com.proyecto.servicios.exception;

import com.fasterxml.jackson.core.JsonParseException;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.exc.InvalidFormatException;
import com.fasterxml.jackson.databind.exc.MismatchedInputException;
import com.proyecto.servicios.exception.clientes.ClienteNoEncontradoException;
import com.proyecto.servicios.exception.clientes.ClienteYaRegistradoException;
import com.proyecto.servicios.exception.clientes.CorreoDuplicadoException;
import com.proyecto.servicios.exception.clientes.CredencialesInvalidasException;
import com.proyecto.servicios.exception.clientes.CuentaNoEncontradaException;
import com.proyecto.servicios.exception.clientes.CurpDuplicadaException;
import com.proyecto.servicios.exception.clientes.LoginNoEncontradoException;
import com.proyecto.servicios.exception.clientes.RfcDuplicadoException;
import com.proyecto.servicios.exception.clientes.ValidacionNegocioException;
import com.proyecto.servicios.exception.gestopago.GestoPagoAuthenticationException;
import com.proyecto.servicios.exception.gestopago.GestoPagoBadResponseException;
import com.proyecto.servicios.exception.gestopago.GestoPagoCommunicationException;
import com.proyecto.servicios.exception.gestopago.GestoPagoTimeoutException;
import com.proyecto.servicios.exception.gestopago.GestoPagoTokenUnavailableException;
import com.proyecto.servicios.exception.pagos.CodigoConfirmacionExpiradoException;
import com.proyecto.servicios.exception.pagos.CodigoConfirmacionInvalidoException;
import com.proyecto.servicios.exception.pagos.EstadoPagoInvalidoException;
import com.proyecto.servicios.exception.pagos.IntentosCodigoAgotadosException;
import com.proyecto.servicios.exception.pagos.OperacionNoAutorizadaException;
import com.proyecto.servicios.exception.pagos.PagoDuplicadoException;
import com.proyecto.servicios.exception.pagos.PagoNoEncontradoException;
import com.proyecto.servicios.exception.pagos.PagoRechazadoProveedorException;
import com.proyecto.servicios.exception.pagos.ProductoCatalogoException;
import com.proyecto.servicios.exception.pagos.SaldoInsuficienteException;
import com.proyecto.servicios.exception.pagos.SesionInvalidaException;
import com.proyecto.servicios.model.GenericResponse;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import org.hibernate.validator.internal.engine.path.PathImpl;
import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpInputMessage;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GlobalExceptionHandlerTest {

    private enum Color { ROJO, AZUL }

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @SuppressWarnings("unused")
    private void metodoDeEjemplo(String parametro) {
        // Solo sirve para obtener un MethodParameter real en las pruebas
    }

    private MethodParameter parametroDeEjemplo() throws NoSuchMethodException {
        Method metodo = GlobalExceptionHandlerTest.class.getDeclaredMethod("metodoDeEjemplo", String.class);
        return new MethodParameter(metodo, 0);
    }

    private void verificar(ResponseEntity<GenericResponse> respuesta, HttpStatus estatus, int codigo) {
        assertEquals(estatus, respuesta.getStatusCode());
        assertNotNull(respuesta.getBody());
        assertEquals(codigo, respuesta.getBody().getCodigo());
        assertNotNull(respuesta.getBody().getMensaje());
    }

    // ------------------------------------------------------------- GestoPago

    @Test
    void autenticacion_mapeaCadaMotivo() {
        for (GestoPagoAuthenticationException.Motivo motivo : GestoPagoAuthenticationException.Motivo.values()) {
            ResponseEntity<GenericResponse> r = handler.handleAutenticacion(new GestoPagoAuthenticationException(motivo));
            assertNotNull(r.getBody());
            if (motivo == GestoPagoAuthenticationException.Motivo.DESCONOCIDO) {
                assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, r.getStatusCode());
                assertEquals(9, r.getBody().getCodigo());
            } else {
                assertEquals(HttpStatus.UNAUTHORIZED, r.getStatusCode());
            }
        }
    }

    @Test
    void errores_gestoPago() {
        verificar(handler.handleTokenNoDisponible(new GestoPagoTokenUnavailableException("sin token")),
                HttpStatus.SERVICE_UNAVAILABLE, 5);
        verificar(handler.handleTimeout(new GestoPagoTimeoutException("tardo", new RuntimeException())),
                HttpStatus.GATEWAY_TIMEOUT, 6);
        verificar(handler.handleComunicacion(new GestoPagoCommunicationException("caido", new RuntimeException())),
                HttpStatus.BAD_GATEWAY, 7);
        verificar(handler.handleRespuestaNoExitosa(new GestoPagoBadResponseException("mal", "99")),
                HttpStatus.BAD_GATEWAY, 8);
    }

    @Test
    void construir_usaMensajePorDefectoCuandoElMensajeEsNulo() {
        ResponseEntity<GenericResponse> r = handler.handleTokenNoDisponible(new GestoPagoTokenUnavailableException(null));
        assertNotNull(r.getBody());
        assertEquals("No fue posible obtener un token valido de GestoPago", r.getBody().getMensaje());
    }

    // -------------------------------------------------------------- Clientes

    @Test
    void clientes_noEncontrado_duplicado_negocio_credenciales() {
        verificar(handler.handleNoEncontrado(new ClienteNoEncontradoException("x")), HttpStatus.NOT_FOUND, 404);
        verificar(handler.handleNoEncontrado(new CuentaNoEncontradaException("1")), HttpStatus.NOT_FOUND, 404);
        verificar(handler.handleNoEncontrado(new LoginNoEncontradoException(1)), HttpStatus.NOT_FOUND, 404);
        verificar(handler.handleDuplicado(new CurpDuplicadaException("c")), HttpStatus.CONFLICT, 409);
        verificar(handler.handleDuplicado(new RfcDuplicadoException("r")), HttpStatus.CONFLICT, 409);
        verificar(handler.handleDuplicado(new CorreoDuplicadoException("a@b.c")), HttpStatus.CONFLICT, 409);
        verificar(handler.handleDuplicado(new ClienteYaRegistradoException("ya")), HttpStatus.CONFLICT, 409);
        verificar(handler.handleValidacionNegocio(new ValidacionNegocioException("mal")), HttpStatus.BAD_REQUEST, 400);
        verificar(handler.handleCredenciales(new CredencialesInvalidasException("no")), HttpStatus.UNAUTHORIZED, 401);
    }

    // ----------------------------------------------------------------- Pagos

    @Test
    void pagos_cadaExcepcionTieneSuEstatus() {
        verificar(handler.handlePagoNoEncontrado(new PagoNoEncontradoException(5)), HttpStatus.NOT_FOUND, 404);
        verificar(handler.handleSesionOCodigoInvalido(new SesionInvalidaException("s")), HttpStatus.UNAUTHORIZED, 401);
        verificar(handler.handleSesionOCodigoInvalido(new CodigoConfirmacionInvalidoException("c")),
                HttpStatus.UNAUTHORIZED, 401);
        verificar(handler.handleOperacionNoAutorizada(new OperacionNoAutorizadaException("o")), HttpStatus.FORBIDDEN, 403);
        verificar(handler.handleProductoCatalogo(new ProductoCatalogoException("p", true)), HttpStatus.NOT_FOUND, 404);
        verificar(handler.handleProductoCatalogo(new ProductoCatalogoException("p", false)),
                HttpStatus.UNPROCESSABLE_ENTITY, 422);
        verificar(handler.handleUnprocessable(new SaldoInsuficienteException("s")), HttpStatus.UNPROCESSABLE_ENTITY, 422);
        verificar(handler.handleUnprocessable(new PagoRechazadoProveedorException("r")),
                HttpStatus.UNPROCESSABLE_ENTITY, 422);
        verificar(handler.handleConflictoPago(new PagoDuplicadoException("d")), HttpStatus.CONFLICT, 409);
        verificar(handler.handleConflictoPago(new EstadoPagoInvalidoException("e")), HttpStatus.CONFLICT, 409);
        verificar(handler.handleCodigoExpirado(new CodigoConfirmacionExpiradoException("x")), HttpStatus.GONE, 410);
        verificar(handler.handleIntentosAgotados(new IntentosCodigoAgotadosException("i")), HttpStatus.LOCKED, 423);
    }

    // ------------------------------------------------------ Validacion entrada

    @Test
    void validacionCampos_unePorPuntoYComa() throws Exception {
        BeanPropertyBindingResult resultado = new BeanPropertyBindingResult(new Object(), "peticion");
        resultado.addError(new FieldError("peticion", "nombre", "es obligatorio"));
        resultado.addError(new FieldError("peticion", "curp", "es invalida"));
        MethodArgumentNotValidException ex = new MethodArgumentNotValidException(parametroDeEjemplo(), resultado);

        ResponseEntity<GenericResponse> r = handler.handleValidacionCampos(ex);

        verificar(r, HttpStatus.BAD_REQUEST, 400);
        assertEquals("nombre: es obligatorio; curp: es invalida", r.getBody().getMensaje());
    }

    @Test
    @SuppressWarnings("unchecked")
    void restricciones_usanSoloElUltimoNodoDeLaRuta() {
        ConstraintViolation<Object> violacion = mock(ConstraintViolation.class);
        when(violacion.getPropertyPath()).thenReturn(PathImpl.createPathFromString("metodo.arg0.numeroCuenta"));
        when(violacion.getMessage()).thenReturn("debe tener 16 digitos");
        ConstraintViolation<Object> simple = mock(ConstraintViolation.class);
        when(simple.getPropertyPath()).thenReturn(PathImpl.createPathFromString("monto"));
        when(simple.getMessage()).thenReturn("debe ser mayor a 0");

        ResponseEntity<GenericResponse> r = handler.handleRestricciones(
                new ConstraintViolationException(Set.of(violacion, simple)));

        verificar(r, HttpStatus.BAD_REQUEST, 400);
        String mensaje = r.getBody().getMensaje();
        assertTrue(mensaje.contains("numeroCuenta: debe tener 16 digitos"));
        assertTrue(mensaje.contains("monto: debe ser mayor a 0"));
    }

    private HttpMessageNotReadableException ilegible(Throwable causa) {
        return new HttpMessageNotReadableException("x", causa, mock(HttpInputMessage.class));
    }

    private ResponseEntity<GenericResponse> formatoInvalido(Class<?> tipo) {
        InvalidFormatException ife = InvalidFormatException.from((JsonParser) null, "valor malo", "abc", tipo);
        ife.prependPath(new Object(), "campo");
        return handler.handleCuerpoIlegible(ilegible(ife));
    }

    @Test
    void cuerpoIlegible_describeCadaTipoDeDato() {
        assertTrue(formatoInvalido(LocalDate.class).getBody().getMensaje().contains("yyyy/MM/dd"));
        assertTrue(formatoInvalido(Integer.class).getBody().getMensaje().contains("numero entero"));
        assertTrue(formatoInvalido(long.class).getBody().getMensaje().contains("numero entero"));
        assertTrue(formatoInvalido(Double.class).getBody().getMensaje().contains("decimales"));
        assertTrue(formatoInvalido(BigDecimal.class).getBody().getMensaje().contains("decimales"));
        assertTrue(formatoInvalido(Boolean.class).getBody().getMensaje().contains("true o false"));
        assertTrue(formatoInvalido(Color.class).getBody().getMensaje().contains("ROJO"));
        assertTrue(formatoInvalido(String.class).getBody().getMensaje().contains("texto"));
        assertTrue(formatoInvalido(UUID.class).getBody().getMensaje().contains("UUID"));
        ResponseEntity<GenericResponse> r = formatoInvalido(Integer.class);
        assertEquals(HttpStatus.BAD_REQUEST, r.getStatusCode());
        assertTrue(r.getBody().getMensaje().startsWith("El campo 'campo' debe ser"));
    }

    @Test
    void cuerpoIlegible_tipoNuloUsaTextoGenerico() {
        InvalidFormatException ife = InvalidFormatException.from((JsonParser) null, "mal", "abc", null);
        ife.prependPath(new Object(), "campo");
        String mensaje = handler.handleCuerpoIlegible(ilegible(ife)).getBody().getMensaje();
        assertTrue(mensaje.contains("un valor del tipo correcto"));
    }

    @Test
    void cuerpoIlegible_otrosCasos() {
        MismatchedInputException sinCampo = MismatchedInputException.from((JsonParser) null, Integer.class, "mal");
        assertTrue(handler.handleCuerpoIlegible(ilegible(sinCampo)).getBody().getMensaje()
                .contains("se esperaba un objeto JSON"));

        MismatchedInputException conCampo = MismatchedInputException.from((JsonParser) null, Integer.class, "mal");
        conCampo.prependPath(new Object(), "edad");
        assertTrue(handler.handleCuerpoIlegible(ilegible(conCampo)).getBody().getMensaje()
                .contains("El campo 'edad' tiene un formato incorrecto"));

        assertTrue(handler.handleCuerpoIlegible(ilegible(new JsonParseException((JsonParser) null, "mal")))
                .getBody().getMensaje().contains("no es un JSON valido"));

        assertTrue(handler.handleCuerpoIlegible(ilegible(null)).getBody().getMensaje()
                .contains("No se pudo leer el cuerpo"));
    }

    @Test
    void tipoParametro_yParametroFaltante() throws Exception {
        MethodArgumentTypeMismatchException tipo = new MethodArgumentTypeMismatchException(
                "abc", Integer.class, "id", parametroDeEjemplo(), new RuntimeException());
        ResponseEntity<GenericResponse> r = handler.handleTipoParametro(tipo);
        verificar(r, HttpStatus.BAD_REQUEST, 400);
        assertTrue(r.getBody().getMensaje().contains("'id'"));

        for (String nombreTipo : List.of("Integer", "int", "Long", "long", "Double", "double", "Boolean",
                "boolean", "LocalDate", "String", "Otro")) {
            ResponseEntity<GenericResponse> falta = handler.handleParametroFaltante(
                    new MissingServletRequestParameterException("campo", nombreTipo));
            verificar(falta, HttpStatus.BAD_REQUEST, 400);
            assertTrue(falta.getBody().getMensaje().contains("'campo'"));
        }
    }

    // ----------------------------------------------------------- Errores HTTP

    @Test
    void erroresHttp() {
        ResponseEntity<GenericResponse> ruta = handler.handleRutaInexistente(
                new NoResourceFoundException(HttpMethod.GET, "no/existe"));
        verificar(ruta, HttpStatus.NOT_FOUND, 404);
        assertTrue(ruta.getBody().getMensaje().contains("/no/existe"));

        ResponseEntity<GenericResponse> metodo = handler.handleMetodoNoPermitido(
                new HttpRequestMethodNotSupportedException("DELETE", List.of("GET", "POST")));
        verificar(metodo, HttpStatus.METHOD_NOT_ALLOWED, 405);
        assertTrue(metodo.getBody().getMensaje().contains("DELETE"));

        ResponseEntity<GenericResponse> sinLista = handler.handleMetodoNoPermitido(
                new HttpRequestMethodNotSupportedException("PUT"));
        assertTrue(sinLista.getBody().getMensaje().contains("ninguno"));

        ResponseEntity<GenericResponse> contenido = handler.handleTipoContenido(
                new HttpMediaTypeNotSupportedException(MediaType.TEXT_PLAIN, List.of(MediaType.APPLICATION_JSON)));
        verificar(contenido, HttpStatus.UNSUPPORTED_MEDIA_TYPE, 415);
        assertTrue(contenido.getBody().getMensaje().contains("text/plain"));

        ResponseEntity<GenericResponse> sinContenido = handler.handleTipoContenido(
                new HttpMediaTypeNotSupportedException("sin tipo"));
        assertTrue(sinContenido.getBody().getMensaje().contains("ninguno"));
    }

    @Test
    void integridadDeDatos_yErrorGenerico() {
        ResponseEntity<GenericResponse> integridad = handler.handleIntegridadDatos(
                new DataIntegrityViolationException("dup", new RuntimeException("llave duplicada")));
        verificar(integridad, HttpStatus.CONFLICT, 409);

        ResponseEntity<GenericResponse> generico = handler.handleGenerico(new RuntimeException("boom"));
        verificar(generico, HttpStatus.INTERNAL_SERVER_ERROR, 9);
        assertTrue(generico.getBody().getMensaje().contains("error inesperado"));
    }
}