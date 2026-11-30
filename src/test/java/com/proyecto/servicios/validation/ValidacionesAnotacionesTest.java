package com.proyecto.servicios.validation;

import com.proyecto.servicios.service.NacionalidadService;
import com.proyecto.servicios.util.RfcValidador;
import jakarta.validation.ConstraintValidatorContext;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ValidacionesAnotacionesTest {

    private final ConstraintValidatorContext contexto = mock(ConstraintValidatorContext.class, RETURNS_DEEP_STUBS);

    // -------------------------------------------------------------------- CURP

    @Test
    void curp_nuloEsValido_yCurpCorrectaTambien() {
        Curp.Validador validador = new Curp.Validador();
        assertTrue(validador.isValid(null, contexto));
        assertTrue(validador.isValid("CAOJ950518MGTMLQ08", contexto));
        verify(contexto, never()).disableDefaultConstraintViolation();
    }

    @Test
    void curp_invalida_construyeElMensajeDeError() {
        Curp.Validador validador = new Curp.Validador();
        assertFalse(validador.isValid("CAOJ950518MGTMLQ09", contexto));
        assertFalse(validador.isValid("   ", contexto));
        verify(contexto, org.mockito.Mockito.atLeastOnce()).disableDefaultConstraintViolation();
    }

    // --------------------------------------------------------------------- RFC

    @Test
    void rfc_porDefectoEsPersonaFisica() {
        Rfc.Validador validador = new Rfc.Validador();
        assertTrue(validador.isValid(null, contexto));
        assertTrue(validador.isValid("CAOJ950518AB9", contexto));
        assertFalse(validador.isValid("ABC", contexto));
        verify(contexto).disableDefaultConstraintViolation();
    }

    @Test
    void rfc_tipoMoral_rechazaUnRfcDePersonaFisica() {
        Rfc anotacion = mock(Rfc.class);
        when(anotacion.tipo()).thenReturn(RfcValidador.Tipo.MORAL);
        Rfc.Validador validador = new Rfc.Validador();
        validador.initialize(anotacion);

        assertFalse(validador.isValid("CAOJ950518AB9", contexto));
    }

    @Test
    void rfc_tipoCualquiera_aceptaPersonaFisica() {
        Rfc anotacion = mock(Rfc.class);
        when(anotacion.tipo()).thenReturn(RfcValidador.Tipo.CUALQUIERA);
        Rfc.Validador validador = new Rfc.Validador();
        validador.initialize(anotacion);

        assertTrue(validador.isValid("CAOJ950518AB9", contexto));
    }

    // -------------------------------------------------------------- CodigoPais

    @Test
    void codigoPais_nuloOVacioSonValidos_yConsultaElCatalogo() {
        NacionalidadService nacionalidades = mock(NacionalidadService.class);
        when(nacionalidades.esCodigoValido("MX")).thenReturn(true);
        when(nacionalidades.esCodigoValido("ZZ")).thenReturn(false);
        CodigoPais.Validador validador = new CodigoPais.Validador(nacionalidades);

        assertTrue(validador.isValid(null, contexto));
        assertTrue(validador.isValid("  ", contexto));
        assertTrue(validador.isValid("MX", contexto));
        assertFalse(validador.isValid("ZZ", contexto));
    }

    // ------------------------------------------------------------ NumeroCuenta

    @Test
    void numeroCuenta_nuloEsValido_yLaLongitudDebeSerDieciseis() {
        NumeroCuenta.Validador validador = new NumeroCuenta.Validador();
        assertTrue(validador.isValid(null, contexto));
        assertTrue(validador.isValid("1234567890123456", contexto));
        assertFalse(validador.isValid("123", contexto));
        assertFalse(validador.isValid("123456789012345A", contexto));
    }
}