package com.proyecto.servicios.model;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Comprueba que las expresiones regulares de los DTO aceptan y rechazan lo esperado. */
class ExpresionesRegularesModelosTest {

    private static final Validator VALIDADOR = Validation.buildDefaultValidatorFactory().getValidator();

    private static boolean esValida(Object objeto, String propiedad) {
        return VALIDADOR.validateProperty(objeto, propiedad).isEmpty();
    }

    private static boolean correoValido(String correo) {
        LoginRequest request = new LoginRequest();
        request.setCorreoElectronico(correo);
        return esValida(request, "correoElectronico");
    }

    private static boolean nombreBuscarValido(String nombre) {
        BuscarClienteRequest request = new BuscarClienteRequest();
        request.setNombre(nombre);
        return esValida(request, "nombre");
    }

    private static boolean nombreClienteValido(String nombre) {
        ClienteRequest request = new ClienteRequest();
        request.setNombre(nombre);
        return esValida(request, "nombre");
    }

    private static boolean nombreActualizaValido(String nombre) {
        ActualizaClienteRequest request = new ActualizaClienteRequest();
        request.setNombre(nombre);
        return esValida(request, "nombre");
    }

    private static boolean segundoNombreActualizaValido(String segundoNombre) {
        ActualizaClienteRequest request = new ActualizaClienteRequest();
        request.setSegundoNombre(segundoNombre);
        return esValida(request, "segundoNombre");
    }

    @Test
    void correo_aceptaFormatosNormales() {
        assertTrue(correoValido("juana@example.com"));
        assertTrue(correoValido("juana.camarillo+pagos@sub.dominio.com.mx"));
        assertTrue(correoValido("a_b-c%d@mi-dominio.org"));
    }

    @Test
    void correo_rechazaFormatosIncorrectos() {
        assertFalse(correoValido("juana@"));
        assertFalse(correoValido("juana@example"));
        assertFalse(correoValido("juana@example.c"));
        assertFalse(correoValido("juana@exa..mple.com"));
        assertFalse(correoValido("juana@.example.com"));
        assertFalse(correoValido("juana example@x.com"));
        assertFalse(correoValido("@example.com"));
        assertFalse(correoValido("juana@example.com."));
    }

    @Test
    void nombreAbuscar_aceptaPalabrasSeparadasPorUnEspacio() {
        assertTrue(nombreBuscarValido("juana"));
        assertTrue(nombreBuscarValido("juana camarillo"));
        assertTrue(nombreBuscarValido("José Pérez Ñandú"));
    }

    @Test
    void nombreAbuscar_rechazaEspaciosDeMasNumerosYSimbolos() {
        assertFalse(nombreBuscarValido("juana  camarillo"));
        assertFalse(nombreBuscarValido(" juana"));
        assertFalse(nombreBuscarValido("juana "));
        assertFalse(nombreBuscarValido("juana1"));
        assertFalse(nombreBuscarValido("juana_camarillo"));
    }

    @Test
    void nombreCliente_usaLasMismasReglas() {
        assertTrue(nombreClienteValido("Juana Jaqueline"));
        assertFalse(nombreClienteValido("Juana  Jaqueline"));
        assertFalse(nombreClienteValido("Juana "));
        assertFalse(nombreClienteValido("Ju4na"));
    }

    @Test
    void nombreActualiza_yCampoOpcionalPermiteVacio() {
        assertTrue(nombreActualizaValido("Maria Lopez"));
        assertFalse(nombreActualizaValido("Maria  Lopez"));
        assertFalse(nombreActualizaValido("Maria "));

        assertTrue(segundoNombreActualizaValido(""));
        assertTrue(segundoNombreActualizaValido("Jaqueline"));
        assertFalse(segundoNombreActualizaValido("Jaqueline  Ana"));
        assertFalse(segundoNombreActualizaValido(" Ana"));
    }
}
