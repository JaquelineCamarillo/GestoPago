package com.proyecto.servicios.service;

import com.proyecto.servicios.client.GestoPagoAuthClient;
import com.proyecto.servicios.entity.gestopago.GestoPagoToken;
import com.proyecto.servicios.exception.gestopago.GestoPagoTokenUnavailableException;
import com.proyecto.servicios.mapper.GestoPagoTokenMapper;
import com.proyecto.servicios.model.gestopago.GestoPagoAuthResponse;
import com.proyecto.servicios.repositorys.gestopago.GestoPagoTokenRepository;
import com.proyecto.servicios.service.Impl.GestoPagoTokenServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.test.util.ReflectionTestUtils;
import static org.mockito.Mockito.doReturn;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class GestoPagoTokenServiceImplTest {

    private static final Integer DISTRIBUIDOR = 83;
    private static final String DISPOSITIVO = "DEV-1";

    @Mock
    private GestoPagoAuthClient authClient;
    @Mock
    private GestoPagoTokenRepository tokenRepository;
    @Mock
    private GestoPagoTokenMapper tokenMapper;

    private GestoPagoTokenServiceImpl service;

    @BeforeEach
    void preparar() {
        service = new GestoPagoTokenServiceImpl(authClient, tokenRepository, tokenMapper);
        ReflectionTestUtils.setField(service, "idDistribuidor", DISTRIBUIDOR);
        ReflectionTestUtils.setField(service, "codigoDispositivo", DISPOSITIVO);
        ReflectionTestUtils.setField(service, "password", "clave");
        when(tokenRepository.save(any(GestoPagoToken.class))).thenAnswer(i -> i.getArgument(0));
        doAnswer(i -> {
            GestoPagoAuthResponse r = i.getArgument(0);
            GestoPagoToken t = i.getArgument(1);
            t.setToken(r.getToken());
            return null;
        }).when(tokenMapper).updateEntity(any(), any());
        when(tokenMapper.toEntity(any())).thenAnswer(i -> {
            GestoPagoAuthResponse r = i.getArgument(0);
            GestoPagoToken t = new GestoPagoToken();
            t.setToken(r.getToken());
            return t;
        });
    }

    private GestoPagoAuthResponse respuesta(String token) {
        GestoPagoAuthResponse r = new GestoPagoAuthResponse();
        r.setToken(token);
        return r;
    }

    private GestoPagoToken tokenGuardado(String valor, Long expiresIn, LocalDateTime actualizado) {
        GestoPagoToken t = new GestoPagoToken();
        t.setToken(valor);
        t.setExpiresIn(expiresIn);
        t.setFechaActualizacion(actualizado);
        return t;
    }

    private void repositorioDevuelve(GestoPagoToken token) {
        when(tokenRepository.findByIdDistribuidorAndCodigoDispositivo(DISTRIBUIDOR, DISPOSITIVO))
                .thenReturn(Optional.ofNullable(token));
    }

    @Test
    void obtenerTokenBearer_tokenVigente_noAutentica() {
        repositorioDevuelve(tokenGuardado("vigente", 3600L, LocalDateTime.now()));

        assertEquals("vigente", service.obtenerTokenBearer());
        verify(authClient, never()).authenticate(any(), any(), any());
    }

    @Test
    void obtenerTokenBearer_tokenExpirado_renuevaYActualizaElExistente() {
        repositorioDevuelve(tokenGuardado("viejo", 3600L, LocalDateTime.now().minusHours(2)));
        when(authClient.authenticate(DISTRIBUIDOR, DISPOSITIVO, "clave")).thenReturn(respuesta("nuevo"));

        assertEquals("nuevo", service.obtenerTokenBearer());
        verify(tokenRepository).save(any(GestoPagoToken.class));
    }

    @Test
    void obtenerTokenBearer_sinDatosDeVigencia_seConsideraExpirado() {
        repositorioDevuelve(tokenGuardado("viejo", null, LocalDateTime.now()));
        when(authClient.authenticate(DISTRIBUIDOR, DISPOSITIVO, "clave")).thenReturn(respuesta("nuevo"));
        assertEquals("nuevo", service.obtenerTokenBearer());

        repositorioDevuelve(tokenGuardado("viejo", 3600L, null));
        assertEquals("nuevo", service.obtenerTokenBearer());
    }

    @Test
    void obtenerTokenBearer_sinTokenGuardado_creaUnoNuevo() {
        repositorioDevuelve(null);
        when(authClient.authenticate(DISTRIBUIDOR, DISPOSITIVO, "clave")).thenReturn(respuesta("creado"));

        assertEquals("creado", service.obtenerTokenBearer());
    }

    @Test
    void obtenerTokenBearer_respuestaSinToken_lanzaExcepcion() {
        repositorioDevuelve(null);
        when(authClient.authenticate(DISTRIBUIDOR, DISPOSITIVO, "clave")).thenReturn(null);
        assertThrows(GestoPagoTokenUnavailableException.class, () -> service.obtenerTokenBearer());

        when(authClient.authenticate(DISTRIBUIDOR, DISPOSITIVO, "clave")).thenReturn(respuesta("  "));
        assertThrows(GestoPagoTokenUnavailableException.class, () -> service.obtenerTokenBearer());
    }

    @Test
    void obtenerTokenBearer_tokenPersistidoSinValor_lanzaExcepcion() {
        repositorioDevuelve(null);
        when(authClient.authenticate(DISTRIBUIDOR, DISPOSITIVO, "clave")).thenReturn(respuesta("algo"));
        doReturn(new GestoPagoToken()).when(tokenMapper).toEntity(any());

        assertThrows(GestoPagoTokenUnavailableException.class, () -> service.obtenerTokenBearer());
    }

    @Test
    void renovarToken_funciona_yNoPropagaErrores() {
        repositorioDevuelve(null);
        when(authClient.authenticate(DISTRIBUIDOR, DISPOSITIVO, "clave")).thenReturn(respuesta("job"));
        assertDoesNotThrow(() -> service.renovarToken());
        verify(tokenRepository).save(any(GestoPagoToken.class));

        when(authClient.authenticate(DISTRIBUIDOR, DISPOSITIVO, "clave")).thenThrow(new RuntimeException("caido"));
        assertDoesNotThrow(() -> service.renovarToken());
    }

    @Test
    void obtenerTokenActivo_delegaEnElRepositorio() {
        GestoPagoToken token = tokenGuardado("t", 10L, LocalDateTime.now());
        repositorioDevuelve(token);

        assertTrue(service.obtenerTokenActivo(DISTRIBUIDOR, DISPOSITIVO).isPresent());
    }
}