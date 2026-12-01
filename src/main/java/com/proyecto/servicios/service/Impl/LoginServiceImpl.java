package com.proyecto.servicios.service.Impl;

import java.time.ZoneId;

import com.proyecto.servicios.entity.sf.Cliente;
import com.proyecto.servicios.entity.sf.Login;
import com.proyecto.servicios.exception.clientes.ClienteNoEncontradoException;
import com.proyecto.servicios.exception.clientes.CorreoDuplicadoException;
import com.proyecto.servicios.exception.clientes.CredencialesInvalidasException;
import com.proyecto.servicios.exception.clientes.LoginNoEncontradoException;
import com.proyecto.servicios.exception.clientes.PasswordIncorrectaException;
import com.proyecto.servicios.exception.clientes.UsuarioNoEncontradoException;
import com.proyecto.servicios.exception.clientes.ValidacionNegocioException;
import com.proyecto.servicios.model.*;
import com.proyecto.servicios.repositorys.sf.ClienteRepository;
import com.proyecto.servicios.repositorys.sf.LoginRepository;
import com.proyecto.servicios.service.EmailService;
import com.proyecto.servicios.service.LoginService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.crypto.encrypt.TextEncryptor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Service
@Slf4j
public class LoginServiceImpl implements LoginService {

    private static final long MINUTOS_INACTIVIDAD = 5;
    private static final long MINUTOS_VIGENCIA_OTP_REGISTRO = 10;
    private static final long MINUTOS_VIGENCIA_OTP_LOGIN = 5;
    private static final int MAX_INTENTOS_OTP = 5;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    /** Distancia euclidiana maxima entre embeddings para considerarlos la misma persona. */
    private static final double UMBRAL_DISTANCIA_FACIAL = 0.6;

    private final LoginRepository loginRepository;
    private final ClienteRepository clienteRepository;
    private final TextEncryptor textEncryptor;
    private final EmailService emailService;
    private final Map<String, CodigoTemporal> codigosTemporales = new ConcurrentHashMap<>();

    private static final class CodigoTemporal {
        final String codigo;
        final LocalDateTime expiracion;
        int intentos;

        CodigoTemporal(String codigo, LocalDateTime expiracion) {
            this.codigo = codigo;
            this.expiracion = expiracion;
            this.intentos = 0;
        }
    }

    @Autowired
    public LoginServiceImpl(LoginRepository loginRepository,
                            ClienteRepository clienteRepository,
                            TextEncryptor textEncryptor,
                            @Autowired(required = false) EmailService emailService) {
        this.loginRepository = loginRepository;
        this.clienteRepository = clienteRepository;
        this.textEncryptor = textEncryptor;
        this.emailService = emailService;
    }

    public LoginServiceImpl(LoginRepository loginRepository,
                            ClienteRepository clienteRepository,
                            TextEncryptor textEncryptor) {
        this(loginRepository, clienteRepository, textEncryptor, null);
    }

    @Override
    @Transactional
    public GenericResponse registrarCredenciales(RegistrarCredencialesRequest request) {
        Cliente cliente = clienteRepository.findById(request.getClienteId())
                .orElseThrow(() -> new ClienteNoEncontradoException("No existe un cliente con id: " + request.getClienteId()));

        Login login = loginRepository.findByClienteId(cliente.getId()).orElseGet(Login::new);
        login.setCliente(cliente);
        login.setPasswordCifrado(textEncryptor.encrypt(request.getPassword()));
        if (request.getEmbeddingFacial() != null && !request.getEmbeddingFacial().isBlank()) {
            login.setEmbeddingFacialCifrado(textEncryptor.encrypt(request.getEmbeddingFacial()));
        }
        if (login.getActivo() == null) login.setActivo(false);
        loginRepository.save(login);

        GenericResponse response = new GenericResponse();
        response.setCodigo(0);
        response.setMensaje("Credenciales registradas correctamente");
        return response;
    }

    @Override
    @Transactional
    public LoginResponse iniciarSesion(LoginRequest request) {
        Login login = buscarLoginPorCorreo(request.getCorreoElectronico());

        String passwordGuardado;
        try {
            passwordGuardado = textEncryptor.decrypt(login.getPasswordCifrado());
        } catch (Exception e) {
            log.error("Fallo al descifrar password para {}: {}", request.getCorreoElectronico(), e.getMessage());
            throw new PasswordIncorrectaException();
        }

        boolean coincide = MessageDigest.isEqual(
                passwordGuardado.getBytes(StandardCharsets.UTF_8),
                request.getPassword().getBytes(StandardCharsets.UTF_8));
        if (!coincide) {
            throw new PasswordIncorrectaException();
        }

        return activarSesion(login);
    }

    @Override
    @Transactional
    public LoginResponse iniciarSesionFacial(LoginFacialRequest request) {
        Login login = buscarLoginPorCorreo(request.getCorreoElectronico());

        if (login.getEmbeddingFacialCifrado() == null) {
            throw new CredencialesInvalidasException("El cliente no tiene datos faciales registrados");
        }

        String embeddingGuardado;
        try {
            embeddingGuardado = textEncryptor.decrypt(login.getEmbeddingFacialCifrado());
        } catch (Exception e) {
            log.error("Fallo al descifrar embedding facial para {}: {}", request.getCorreoElectronico(), e.getMessage());
            throw new CredencialesInvalidasException("No se pudieron validar los datos faciales");
        }
        double distancia = distanciaEuclidiana(embeddingGuardado, request.getEmbeddingFacial());
        if (distancia > UMBRAL_DISTANCIA_FACIAL) {
            throw new CredencialesInvalidasException("El rostro no coincide con el registrado");
        }

        return activarSesion(login);
    }

    @Override
    @Transactional
    public GenericResponse cerrarSesion(Integer clienteId) {
        Login login = buscarLogin(clienteId);
        login.setActivo(false);
        login.setTokenCifrado(null);
        loginRepository.save(login);

        GenericResponse response = new GenericResponse();
        response.setCodigo(0);
        response.setMensaje("Sesion cerrada correctamente");
        return response;
    }

    @Override
    @Transactional
    public void registrarActividad(Integer clienteId) {
        loginRepository.findByClienteId(clienteId).ifPresent(login -> {
            login.setUltimaActividad(LocalDateTime.now(ZoneId.systemDefault()));
            loginRepository.save(login);
        });
    }

    @Override
    @Transactional(readOnly = true)
    public GenericResponse enviarCodigoVerificacionRegistro(String correoElectronico) {
        String correo = correoElectronico == null ? "" : correoElectronico.trim();
        if (correo.isBlank()) {
            throw new ValidacionNegocioException("El correo electronico es obligatorio");
        }
        if (clienteRepository.findByCorreoElectronicoIgnoreCase(correo).isPresent()) {
            throw new CorreoDuplicadoException(correo);
        }

        String codigo = generarCodigoSeisDigitos();
        String llave = "REG:" + correo.toLowerCase(Locale.ROOT);
        codigosTemporales.put(llave, new CodigoTemporal(
                codigo, LocalDateTime.now(ZoneId.systemDefault()).plusMinutes(MINUTOS_VIGENCIA_OTP_REGISTRO)));

        if (emailService != null) {
            emailService.enviarCodigoVerificacionCorreo(correo, codigo);
        }
        log.info("Codigo de verificacion de correo generado para registro de {}", correo);
        return GenericResponse.exito("Hemos enviado un codigo de 6 digitos a " + correo);
    }

    @Override
    public GenericResponse confirmarCodigoVerificacionRegistro(String correoElectronico, String codigo) {
        String correo = correoElectronico == null ? "" : correoElectronico.trim();
        validarYConsumirCodigo("REG:" + correo.toLowerCase(Locale.ROOT), codigo);
        return GenericResponse.exito("Correo electronico verificado correctamente");
    }

    @Override
    @Transactional(readOnly = true)
    public GenericResponse enviarCodigoLogin2FA(String correoElectronico) {
        Login login = buscarLoginPorCorreo(correoElectronico);
        Cliente cliente = login.getCliente();
        String correo = cliente.getCorreoElectronico().trim();

        String codigo = generarCodigoSeisDigitos();
        String llave = "LOGIN:" + correo.toLowerCase(Locale.ROOT);
        codigosTemporales.put(llave, new CodigoTemporal(
                codigo, LocalDateTime.now(ZoneId.systemDefault()).plusMinutes(MINUTOS_VIGENCIA_OTP_LOGIN)));

        if (emailService != null) {
            emailService.enviarCodigoLogin2FA(cliente, codigo);
        }
        log.info("Codigo 2FA de inicio de sesion generado para clienteId={}", cliente.getId());
        return GenericResponse.exito("Hemos enviado un codigo 2FA de 6 digitos a " + correo);
    }

    @Override
    @Transactional
    public LoginResponse iniciarSesionConCodigo2FA(String correoElectronico, String codigo) {
        Login login = buscarLoginPorCorreo(correoElectronico);
        String correo = login.getCliente().getCorreoElectronico().trim();
        validarYConsumirCodigo("LOGIN:" + correo.toLowerCase(Locale.ROOT), codigo);
        return activarSesion(login);
    }

    private void validarYConsumirCodigo(String llave, String codigoRecibido) {
        CodigoTemporal registro = codigosTemporales.get(llave);
        if (registro == null) {
            throw new CredencialesInvalidasException("No hay un codigo activo para este correo. Solicita uno nuevo.");
        }
        LocalDateTime ahora = LocalDateTime.now(ZoneId.systemDefault());
        if (ahora.isAfter(registro.expiracion)) {
            codigosTemporales.remove(llave);
            throw new CredencialesInvalidasException("El codigo de verificacion expiro. Solicita uno nuevo.");
        }
        if (registro.intentos >= MAX_INTENTOS_OTP) {
            codigosTemporales.remove(llave);
            throw new CredencialesInvalidasException("Se agotaron los intentos permitidos. Solicita un nuevo codigo.");
        }
        String limpio = codigoRecibido == null ? "" : codigoRecibido.trim();
        boolean coincide = MessageDigest.isEqual(
                registro.codigo.getBytes(StandardCharsets.UTF_8),
                limpio.getBytes(StandardCharsets.UTF_8));
        if (!coincide) {
            registro.intentos++;
            int restantes = Math.max(0, MAX_INTENTOS_OTP - registro.intentos);
            if (restantes == 0) {
                codigosTemporales.remove(llave);
                throw new CredencialesInvalidasException("Codigo incorrecto. Se agotaron los intentos; solicita un nuevo codigo.");
            }
            throw new CredencialesInvalidasException("Codigo incorrecto. Te quedan " + restantes + " intento(s).");
        }
        codigosTemporales.remove(llave);
    }

    private String generarCodigoSeisDigitos() {
        return String.format("%06d", SECURE_RANDOM.nextInt(1_000_000));
    }

    /** Corre cada minuto: apaga (activo=false) las sesiones sin actividad en los ultimos 5 minutos. */
    @Scheduled(fixedRate = 60000)
    @Transactional
    public void cerrarSesionesInactivas() {
        List<Login> activos = loginRepository.findByActivoTrue();
        LocalDateTime limite = LocalDateTime.now(ZoneId.systemDefault()).minusMinutes(MINUTOS_INACTIVIDAD);

        for (Login login : activos) {
            if (login.getUltimaActividad() == null || login.getUltimaActividad().isBefore(limite)) {
                login.setActivo(false);
                loginRepository.save(login);
                log.info("Sesion cerrada por inactividad, clienteId={}", login.getCliente().getId());
            }
        }
    }

    private LoginResponse activarSesion(Login login) {
        String token = UUID.randomUUID().toString();
        login.setTokenCifrado(textEncryptor.encrypt(token));
        login.setActivo(true);
        login.setUltimaActividad(LocalDateTime.now(ZoneId.systemDefault()));
        loginRepository.save(login);
        return new LoginResponse(login.getCliente().getId(), token, true);
    }

    /** Busca al cliente por correo y devuelve sus credenciales; cada fallo tiene su propio mensaje. */
    private Login buscarLoginPorCorreo(String correo) {
        String correoNormalizado = correo == null ? "" : correo.trim();
        Cliente cliente = clienteRepository.findByCorreoElectronicoIgnoreCase(correoNormalizado)
                .orElseThrow(() -> new UsuarioNoEncontradoException(correoNormalizado));

        if (Boolean.FALSE.equals(cliente.getActivo())) {
            throw new CredencialesInvalidasException("El cliente esta dado de baja y no puede iniciar sesion");
        }
        return buscarLogin(cliente.getId());
    }

    private Login buscarLogin(Integer clienteId) {
        return loginRepository.findByClienteId(clienteId)
                .orElseThrow(() -> new LoginNoEncontradoException(clienteId));
    }

    private double distanciaEuclidiana(String vectorA, String vectorB) {
        String[] a = vectorA.split(",");
        String[] b = vectorB.split(",");
        if (a.length != b.length) {
            throw new ValidacionNegocioException("El embedding facial debe tener " + a.length
                    + " valores y se enviaron " + b.length);
        }
        double suma = 0;
        try {
            for (int i = 0; i < a.length; i++) {
                double diff = Double.parseDouble(a[i].trim()) - Double.parseDouble(b[i].trim());
                suma += diff * diff;
            }
        } catch (NumberFormatException e) {
            throw new ValidacionNegocioException(
                    "El embedding facial solo debe contener numeros decimales separados por coma (ejemplo: 0.12,0.55,-0.31)");
        }
        return Math.sqrt(suma);
    }
}