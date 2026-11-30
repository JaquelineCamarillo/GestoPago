package com.proyecto.servicios.service;

import com.proyecto.servicios.client.RestCountriesClient;
import com.proyecto.servicios.model.CatalogoItem;
import com.proyecto.servicios.model.RestCountriesListResponse;
import com.proyecto.servicios.model.RestCountriesListResponse.Codes;
import com.proyecto.servicios.model.RestCountriesListResponse.Data;
import com.proyecto.servicios.model.RestCountriesListResponse.Meta;
import com.proyecto.servicios.model.RestCountriesListResponse.Names;
import com.proyecto.servicios.model.RestCountriesListResponse.Pais;
import com.proyecto.servicios.model.RestCountriesListResponse.Traduccion;
import feign.FeignException;
import feign.Request;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class NacionalidadServiceTest {

    private final RestCountriesClient client = mock(RestCountriesClient.class);
    private final PaisesIsoProvider respaldo = new PaisesIsoProvider();

    private NacionalidadService servicio(String apiKey) {
        return new NacionalidadService(respaldo, client, apiKey, 24);
    }

    private List<Pais> paises(int desde, int cantidad) {
        List<Pais> lista = new ArrayList<>();
        for (int i = desde; i < desde + cantidad; i++) {
            String nombre = "Pais " + String.format("%03d", i);
            lista.add(new Pais(new Names(nombre, Map.of("spa", new Traduccion("oficial", nombre))),
                    new Codes(String.format("P%03d", i))));
        }
        return lista;
    }

    private RestCountriesListResponse pagina(List<Pais> objetos, boolean hayMas) {
        return new RestCountriesListResponse(new Data(objetos, new Meta(0, 0, 100, 0, hayMas)));
    }

    // ---------------------------------------------------------------- respaldo

    @Test
    void sinApiKey_usaLaListaDeRespaldo() {
        NacionalidadService servicio = servicio("   ");

        List<CatalogoItem> lista = servicio.listar();

        assertTrue(lista.size() > 150);
        assertTrue(servicio.esCodigoValido("MX"));
        assertTrue(servicio.esCodigoValido(" us "));
        assertFalse(servicio.esCodigoValido("ZZ"));
        assertFalse(servicio.esCodigoValido(null));
        verify(client, times(0)).listarPaises(anyString(), anyInt(), anyInt(), anyString());
    }

    @Test
    void apiKeyNula_sePuedeConstruir_yVigenciaMinimaDeUnaHora() {
        NacionalidadService servicio = new NacionalidadService(respaldo, client, null, 0);
        assertTrue(servicio.esCodigoValido("MX"));
    }

    // --------------------------------------------------------------------- API

    @Test
    void conApiKey_cargaVariasPaginas_yGuardaEnMemoria() {
        when(client.listarPaises(eq("Bearer clave"), eq(100), eq(0), anyString()))
                .thenReturn(pagina(paises(0, 100), true));
        when(client.listarPaises(eq("Bearer clave"), eq(100), eq(100), anyString()))
                .thenReturn(pagina(paises(100, 60), false));
        NacionalidadService servicio = servicio("clave");

        assertEquals(160, servicio.listar().size());
        assertTrue(servicio.esCodigoValido("p005"));
        servicio.listar();

        verify(client, times(2)).listarPaises(anyString(), anyInt(), anyInt(), anyString());
    }

    @Test
    void conApiKey_ignoraPaisesIncompletos() {
        List<Pais> lista = new ArrayList<>(paises(0, 150));
        lista.add(new Pais(null, null));
        lista.add(new Pais(new Names("Sin codigo", null), new Codes(" ")));
        lista.add(new Pais(new Names(null, null), new Codes("ZZ")));
        when(client.listarPaises(anyString(), anyInt(), anyInt(), anyString()))
                .thenReturn(pagina(lista, false));

        assertEquals(150, servicio("clave").listar().size());
    }

    @Test
    void respuestasSinDatos_caenAlRespaldo() {
        when(client.listarPaises(anyString(), anyInt(), anyInt(), anyString())).thenReturn(null);
        assertTrue(servicio("clave").esCodigoValido("MX"));

        when(client.listarPaises(anyString(), anyInt(), anyInt(), anyString()))
                .thenReturn(new RestCountriesListResponse(null));
        assertTrue(servicio("clave").esCodigoValido("MX"));

        when(client.listarPaises(anyString(), anyInt(), anyInt(), anyString()))
                .thenReturn(new RestCountriesListResponse(new Data(null, null)));
        assertTrue(servicio("clave").esCodigoValido("MX"));
    }

    @Test
    void muyPocosPaises_caeAlRespaldo() {
        when(client.listarPaises(anyString(), anyInt(), anyInt(), anyString()))
                .thenReturn(pagina(paises(0, 10), false));

        NacionalidadService servicio = servicio("clave");

        assertTrue(servicio.listar().size() > 150);
        assertTrue(servicio.esCodigoValido("MX"));
    }

    @Test
    void fallaDeLaApi_caeAlRespaldo_yNoReintentaDeInmediato() {
        Request request = Request.create(Request.HttpMethod.GET, "http://localhost/x", Map.of(), null,
                StandardCharsets.UTF_8, null);
        when(client.listarPaises(anyString(), anyInt(), anyInt(), anyString()))
                .thenThrow(new FeignException.InternalServerError("caido", request, new byte[0], Map.of()));
        NacionalidadService servicio = servicio("clave");

        assertTrue(servicio.esCodigoValido("MX"));
        assertTrue(servicio.esCodigoValido("US"));

        verify(client, times(1)).listarPaises(anyString(), anyInt(), anyInt(), anyString());
    }

    @Test
    void errorInesperado_caeAlRespaldo() {
        when(client.listarPaises(anyString(), anyInt(), anyInt(), anyString()))
                .thenThrow(new IllegalStateException("raro"));

        assertTrue(servicio("clave").esCodigoValido("MX"));
    }

    // ------------------------------------------------------------ modelos

    @Test
    void pais_nombreEnEspanol_ySusRespaldos() {
        assertNull(new Pais(null, null).codigo());
        assertNull(new Pais(null, null).nombreEnEspanol());
        assertEquals("MX", new Pais(null, new Codes("MX")).codigo());

        Pais conSpa = new Pais(new Names("Mexico", Map.of("spa", new Traduccion("Estados", "Mexico ES"))), null);
        assertEquals("Mexico ES", conSpa.nombreEnEspanol());

        Pais spaVacio = new Pais(new Names("Mexico", Map.of("spa", new Traduccion("Estados", " "))), null);
        assertEquals("Mexico", spaVacio.nombreEnEspanol());

        Pais sinSpa = new Pais(new Names("Mexico", Map.of("eng", new Traduccion("x", "y"))), null);
        assertEquals("Mexico", sinSpa.nombreEnEspanol());

        Pais sinTraducciones = new Pais(new Names("Mexico", null), null);
        assertEquals("Mexico", sinTraducciones.nombreEnEspanol());
    }

    @Test
    void data_hayMas() {
        assertFalse(new Data(List.of(), null).hayMas());
        assertFalse(new Data(List.of(), new Meta(1, 1, 1, 0, null)).hayMas());
        assertTrue(new Data(List.of(), new Meta(1, 1, 1, 0, true)).hayMas());
    }
}