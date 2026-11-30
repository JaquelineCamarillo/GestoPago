package com.proyecto.servicios.service;

import com.proyecto.servicios.entity.sf.Cliente;
import com.proyecto.servicios.entity.sf.Login;
import com.proyecto.servicios.exception.clientes.ClienteNoEncontradoException;
import com.proyecto.servicios.exception.clientes.CredencialesInvalidasException;
import com.proyecto.servicios.exception.clientes.LoginNoEncontradoException;
import com.proyecto.servicios.exception.clientes.PasswordIncorrectaException;
import com.proyecto.servicios.exception.clientes.UsuarioNoEncontradoException;
import com.proyecto.servicios.exception.clientes.ValidacionNegocioException;
import com.proyecto.servicios.model.GenericResponse;
import com.proyecto.servicios.model.LoginFacialRequest;
import com.proyecto.servicios.model.LoginRequest;
import com.proyecto.servicios.model.LoginResponse;
import com.proyecto.servicios.model.RegistrarCredencialesRequest;
import com.proyecto.servicios.repositorys.sf.ClienteRepository;
import com.proyecto.servicios.repositorys.sf.LoginRepository;
import com.proyecto.servicios.service.Impl.LoginServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.encrypt.TextEncryptor;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LoginServiceImplTest {

    private static final String CORREO = "juana@example.com";

    @Mock
    private LoginRepository loginRepository;
    @Mock
    private ClienteRepository clienteRepository;
    @Mock
    private TextEncryptor textEncryptor;

    private LoginServiceImpl service;
    private Cliente cliente;
    private Login login;

    @BeforeEach
    void preparar() {
        service = new LoginServiceImpl(loginRepository, clienteRepository, textEncryptor);
        cliente = new Cliente();
        cliente.setId(3);
        cliente.setActivo(true);
        login = new Login();
        login.setCliente(cliente);
    }

    private void clienteExiste() {
        when(clienteRepository.findByCorreoElectronicoIgnoreCase(CORREO)).thenReturn(Optional.of(cliente));
    }

    private void loginExiste() {
        when(loginRepository.findByClienteId(3)).thenReturn(Optional.of(login));
    }

    private LoginRequest loginRequest(String password) {
        LoginRequest request = new LoginRequest();
        request.setCorreoElectronico(" " + CORREO + " ");
        request.setPassword(password);
        return request;
    }

    private LoginFacialRequest facialRequest(String embedding) {
        LoginFacialRequest request = new LoginFacialRequest();
        request.setCorreoElectronico(CORREO);
        request.setEmbeddingFacial(embedding);
        return request;
    }

    // ------------------------------------------------- registrarCredenciales

    @Test
    void registrarCredenciales_clienteNoExiste() {
        when(clienteRepository.findById(3)).thenReturn(Optional.empty());
        RegistrarCredencialesRequest request = new RegistrarCredencialesRequest();
        request.setClienteId(3);
        request.setPassword("secreto");

        assertThrows(ClienteNoEncontradoException.class, () -> service.registrarCredenciales(request));
    }

    @Test
    void registrarCredenciales_creaLoginNuevoConRostro() {
        when(clienteRepository.findById(3)).thenReturn(Optional.of(cliente));
        when(loginRepository.findByClienteId(3)).thenReturn(Optional.empty());
        when(textEncryptor.encrypt("secreto")).thenReturn("pwd-cif");
        when(textEncryptor.encrypt("0.1,0.2")).thenReturn("emb-cif");
        RegistrarCredencialesRequest request = new RegistrarCredencialesRequest();
        request.setClienteId(3);
        request.setPassword("secreto");
        request.setEmbeddingFacial("0.1,0.2");

        GenericResponse respuesta = service.registrarCredenciales(request);

        assertEquals(0, respuesta.getCodigo());
        verify(loginRepository).save(any(Login.class));
    }

    @Test
    void registrarCredenciales_sinRostro_noCifraEmbedding_yConservaActivo() {
        login.setActivo(true);
        when(clienteRepository.findById(3)).thenReturn(Optional.of(cliente));
        when(loginRepository.findByClienteId(3)).thenReturn(Optional.of(login));
        when(textEncryptor.encrypt("secreto")).thenReturn("pwd-cif");
        RegistrarCredencialesRequest request = new RegistrarCredencialesRequest();
        request.setClienteId(3);
        request.setPassword("secreto");
        request.setEmbeddingFacial("   ");

        service.registrarCredenciales(request);

        assertEquals("pwd-cif", login.getPasswordCifrado());
        assertNull(login.getEmbeddingFacialCifrado());
        assertTrue(login.getActivo());
    }

    // ----------------------------------------------------------- iniciarSesion

    @Test
    void iniciarSesion_correoNoRegistrado() {
        when(clienteRepository.findByCorreoElectronicoIgnoreCase(CORREO)).thenReturn(Optional.empty());
        LoginRequest request = loginRequest("x");

        assertThrows(UsuarioNoEncontradoException.class, () -> service.iniciarSesion(request));
    }

    @Test
    void iniciarSesion_clienteDadoDeBaja() {
        cliente.setActivo(false);
        clienteExiste();
        LoginRequest request = loginRequest("x");

        assertThrows(CredencialesInvalidasException.class, () -> service.iniciarSesion(request));
    }

    @Test
    void iniciarSesion_sinLoginRegistrado() {
        clienteExiste();
        when(loginRepository.findByClienteId(3)).thenReturn(Optional.empty());
        LoginRequest request = loginRequest("x");

        assertThrows(LoginNoEncontradoException.class, () -> service.iniciarSesion(request));
    }

    @Test
    void iniciarSesion_passwordIncorrecta() {
        login.setPasswordCifrado("pwd-cif");
        clienteExiste();
        loginExiste();
        when(textEncryptor.decrypt("pwd-cif")).thenReturn("correcta");
        LoginRequest request = loginRequest("otra");

        assertThrows(PasswordIncorrectaException.class, () -> service.iniciarSesion(request));
        verify(loginRepository, never()).save(any());
    }

    @Test
    void iniciarSesion_correcta_activaSesionYDevuelveToken() {
        login.setPasswordCifrado("pwd-cif");
        clienteExiste();
        loginExiste();
        when(textEncryptor.decrypt("pwd-cif")).thenReturn("correcta");
        when(textEncryptor.encrypt(anyString())).thenReturn("token-cif");

        LoginResponse respuesta = service.iniciarSesion(loginRequest("correcta"));

        assertEquals(3, respuesta.getClienteId());
        assertNotNull(respuesta.getToken());
        assertTrue(respuesta.getActivo());
        assertTrue(login.getActivo());
        assertEquals("token-cif", login.getTokenCifrado());
        assertNotNull(login.getUltimaActividad());
        verify(loginRepository).save(login);
    }

    // ---------------------------------------------------------------- facial

    @Test
    void iniciarSesionFacial_sinDatosFaciales() {
        clienteExiste();
        loginExiste();
        LoginFacialRequest request = facialRequest("0.1");

        assertThrows(CredencialesInvalidasException.class, () -> service.iniciarSesionFacial(request));
    }

    @Test
    void iniciarSesionFacial_rostroCoincide() {
        login.setEmbeddingFacialCifrado("emb-cif");
        clienteExiste();
        loginExiste();
        when(textEncryptor.decrypt("emb-cif")).thenReturn("0.10,0.20,0.30");
        when(textEncryptor.encrypt(anyString())).thenReturn("token-cif");

        LoginResponse respuesta = service.iniciarSesionFacial(facialRequest("0.11, 0.21, 0.31"));

        assertTrue(respuesta.getActivo());
        assertTrue(login.getActivo());
    }

    @Test
    void iniciarSesionFacial_rostroDistinto() {
        login.setEmbeddingFacialCifrado("emb-cif");
        clienteExiste();
        loginExiste();
        when(textEncryptor.decrypt("emb-cif")).thenReturn("0,0,0");
        LoginFacialRequest request = facialRequest("5,5,5");

        assertThrows(CredencialesInvalidasException.class, () -> service.iniciarSesionFacial(request));
    }

    @Test
    void iniciarSesionFacial_longitudDistinta() {
        login.setEmbeddingFacialCifrado("emb-cif");
        clienteExiste();
        loginExiste();
        when(textEncryptor.decrypt("emb-cif")).thenReturn("0,0,0");
        LoginFacialRequest request = facialRequest("1,2");

        assertThrows(ValidacionNegocioException.class, () -> service.iniciarSesionFacial(request));
    }

    @Test
    void iniciarSesionFacial_valoresNoNumericos() {
        login.setEmbeddingFacialCifrado("emb-cif");
        clienteExiste();
        loginExiste();
        when(textEncryptor.decrypt("emb-cif")).thenReturn("0,0");
        LoginFacialRequest request = facialRequest("a,b");

        assertThrows(ValidacionNegocioException.class, () -> service.iniciarSesionFacial(request));
    }

    // ------------------------------------------------ cerrar / actividad / job

    @Test
    void cerrarSesion_apagaSesionYBorraToken() {
        login.setActivo(true);
        login.setTokenCifrado("token");
        loginExiste();

        GenericResponse respuesta = service.cerrarSesion(3);

        assertEquals(0, respuesta.getCodigo());
        assertFalse(login.getActivo());
        assertNull(login.getTokenCifrado());
        verify(loginRepository).save(login);
    }

    @Test
    void cerrarSesion_sinLogin() {
        when(loginRepository.findByClienteId(3)).thenReturn(Optional.empty());
        assertThrows(LoginNoEncontradoException.class, () -> service.cerrarSesion(3));
    }

    @Test
    void registrarActividad_actualizaLaFecha_siExisteLogin() {
        loginExiste();
        service.registrarActividad(3);
        assertNotNull(login.getUltimaActividad());
        verify(loginRepository).save(login);
    }

    @Test
    void registrarActividad_sinLogin_noHaceNada() {
        when(loginRepository.findByClienteId(3)).thenReturn(Optional.empty());
        service.registrarActividad(3);
        verify(loginRepository, never()).save(any());
    }

    @Test
    void cerrarSesionesInactivas_soloApagaLasVencidas() {
        Login sinActividad = loginActivo(null);
        Login vieja = loginActivo(LocalDateTime.now().minusMinutes(30));
        Login reciente = loginActivo(LocalDateTime.now());
        when(loginRepository.findByActivoTrue()).thenReturn(List.of(sinActividad, vieja, reciente));

        service.cerrarSesionesInactivas();

        assertFalse(sinActividad.getActivo());
        assertFalse(vieja.getActivo());
        assertTrue(reciente.getActivo());
        verify(loginRepository, never()).save(reciente);
    }

    private Login loginActivo(LocalDateTime ultimaActividad) {
        Login l = new Login();
        l.setCliente(cliente);
        l.setActivo(true);
        l.setUltimaActividad(ultimaActividad);
        return l;
    }
}