package com.proyecto.servicios.service.Impl;

import com.proyecto.servicios.entity.sf.Cliente;
import com.proyecto.servicios.entity.sf.Cuenta;
import com.proyecto.servicios.entity.sf.Domicilio;
import com.proyecto.servicios.exception.clientes.*;
import com.proyecto.servicios.model.ActualizaClienteRequest;
import com.proyecto.servicios.model.BuscarClienteRequest;
import com.proyecto.servicios.model.ClienteRequest;
import com.proyecto.servicios.model.ClienteResponse;
import com.proyecto.servicios.model.GenericResponse;
import com.proyecto.servicios.repositorys.sf.ClienteRepository;
import com.proyecto.servicios.repositorys.sf.ClienteSpecs;
import com.proyecto.servicios.repositorys.sf.CuentaRepository;
import com.proyecto.servicios.repositorys.sf.DomicilioRepository;
import com.proyecto.servicios.service.ClienteService;
import com.proyecto.servicios.service.EmailService;
import com.proyecto.servicios.util.CurpValidador;
import com.proyecto.servicios.util.GeneradorNumeroCuenta;
import com.proyecto.servicios.util.RfcValidador;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.text.Normalizer;
import java.time.LocalDate;
import java.time.Period;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

@Service
@Slf4j
public class ClienteServiceImpl implements ClienteService {

    private static final int EDAD_MINIMA = 18;
    private static final String MSG_CLIENTE_NO_EXISTE = "No existe un cliente con id: ";

    private final ClienteRepository clienteRepository;
    private final DomicilioRepository domicilioRepository;
    private final CuentaRepository cuentaRepository;
    private final EmailService emailService;

    @Autowired
    public ClienteServiceImpl(ClienteRepository clienteRepository,
                              DomicilioRepository domicilioRepository,
                              CuentaRepository cuentaRepository,
                              @Autowired(required = false) EmailService emailService) {
        this.clienteRepository = clienteRepository;
        this.domicilioRepository = domicilioRepository;
        this.cuentaRepository = cuentaRepository;
        this.emailService = emailService;
    }

    public ClienteServiceImpl(ClienteRepository clienteRepository,
                              DomicilioRepository domicilioRepository,
                              CuentaRepository cuentaRepository) {
        this(clienteRepository, domicilioRepository, cuentaRepository, null);
    }

    /** Criterios de busqueda de texto ya limpios (sin espacios, en el formato que guarda la base de datos). */
    private record CriteriosNormalizados(String nombre, String curp, String rfc, String correo,
                                         String cuenta, String sexo, String nacionalidad) {
    }

    // ------------------------------------------------------------------ Crear

    @Override
    @Transactional
    public ClienteResponse creaCliente(ClienteRequest request) {
        validarMayoriaDeEdad(request.getFechaNacimiento());

        String curp = mayusculas(request.getCurp());
        String rfc = mayusculas(request.getRfc());
        String correo = minusculas(request.getCorreoElectronico());
        String telefono = limpiar(request.getTelefonoMovil());
        validarUnicidad(curp, rfc, correo, telefono);

        Cliente cliente = new Cliente();
        cliente.setNombre(limpiar(request.getNombre()));
        cliente.setSegundoNombre(vacioANull(request.getSegundoNombre()));
        cliente.setApellidoPaterno(limpiar(request.getApellidoPaterno()));
        cliente.setApellidoMaterno(limpiar(request.getApellidoMaterno()));
        cliente.setFechaNacimiento(request.getFechaNacimiento());
        cliente.setCurp(curp);
        cliente.setRfc(rfc);
        cliente.setSexo(mayusculas(request.getSexo()));
        cliente.setNacionalidad(mayusculas(request.getNacionalidad()));
        cliente.setEstadoCivil(limpiar(request.getEstadoCivil()));
        cliente.setCorreoElectronico(correo);
        cliente.setTelefonoMovil(request.getTelefonoMovil());
        cliente.setTelefonoAlternativo(vacioANull(request.getTelefonoAlternativo()));
        cliente.setOcupacion(vacioANull(request.getOcupacion()));
        cliente.setEmpresa(vacioANull(request.getEmpresa()));
        cliente.setIngresoMensual(request.getIngresoMensual());
        cliente.setActivo(true);
        cliente = clienteRepository.save(cliente);

        Domicilio domicilio = new Domicilio();
        domicilio.setCliente(cliente);
        domicilio.setCalle(limpiar(request.getCalle()));
        domicilio.setNumeroExterior(limpiar(request.getNumeroExterior()));
        domicilio.setNumeroInterior(vacioANull(request.getNumeroInterior()));
        domicilio.setColonia(limpiar(request.getColonia()));
        domicilio.setMunicipio(limpiar(request.getMunicipio()));
        domicilio.setEstado(limpiar(request.getEstado()));
        domicilio.setCodigoPostal(request.getCodigoPostal());
        domicilio.setPais(mayusculas(request.getPais()));
        domicilioRepository.save(domicilio);

        Cuenta cuenta = new Cuenta();
        cuenta.setCliente(cliente);
        cuenta.setNumeroCuenta(generarNumeroCuentaUnico());
        cuenta.setSaldo(0.0);
        cuenta.setEstatus("ACTIVA");
        cuenta = cuentaRepository.save(cuenta);

        log.info("Cliente creado id={}, cuenta={}", cliente.getId(), cuenta.getNumeroCuenta());

        if (emailService != null) {
            try {
                emailService.enviarBienvenida(cliente, cuenta.getNumeroCuenta());
            } catch (Exception e) {
                log.warn("No se pudo enviar el correo de bienvenida vía Brevo: {}", e.getMessage());
            }
        }

        return aResponse(cliente, cuenta);
    }

    // ---------------------------------------------------------------- Consultas

    @Override
    public ClienteResponse obtenerPorId(Integer id) {
        validarId(id);
        Cliente cliente = clienteRepository.findById(id)
                .orElseThrow(() -> new ClienteNoEncontradoException(MSG_CLIENTE_NO_EXISTE + id));
        return aResponse(cliente, cuentaDe(cliente));
    }

    @Override
    public List<ClienteResponse> obtenerTodos() {
        return clienteRepository.findAll().stream()
                .map(c -> aResponse(c, cuentaDe(c)))
                .toList();
    }

    // ----------------------------------------------------------------- Busqueda

    @Override
    public List<ClienteResponse> buscar(BuscarClienteRequest criterios) {
        if (criterios == null || sinCriterios(criterios)) {
            throw new ValidacionNegocioException(
                    "Debe enviar al menos un criterio de busqueda: id, nombre, curp, rfc, correoElectronico, "
                            + "numeroCuenta, sexo, nacionalidad, activo, fechaRegistroDesde o fechaRegistroHasta");
        }

        // Los formatos ya se validaron en el DTO (@Valid); aqui solo se normalizan los valores.
        CriteriosNormalizados normalizados = normalizar(criterios);
        Specification<Cliente> filtro = construirFiltro(criterios, normalizados);

        List<ClienteResponse> resultado = clienteRepository.findAll(filtro, Sort.by("id")).stream()
                .map(c -> aResponse(c, cuentaDe(c)))
                .toList();

        if (resultado.isEmpty()) {
            throw new ClienteNoEncontradoException("No se encontraron clientes con: "
                    + describirCriterios(criterios, normalizados));
        }
        return resultado;
    }

    private static CriteriosNormalizados normalizar(BuscarClienteRequest c) {
        return new CriteriosNormalizados(
                vacioANull(c.getNombre()),
                Optional.ofNullable(vacioANull(c.getCurp())).map(CurpValidador::normalizar).orElse(null),
                Optional.ofNullable(vacioANull(c.getRfc())).map(RfcValidador::normalizar).orElse(null),
                Optional.ofNullable(vacioANull(c.getCorreoElectronico())).map(ClienteServiceImpl::minusculas).orElse(null),
                Optional.ofNullable(vacioANull(c.getNumeroCuenta())).map(ClienteServiceImpl::mayusculas).orElse(null),
                Optional.ofNullable(vacioANull(c.getSexo())).map(ClienteServiceImpl::mayusculas).orElse(null),
                Optional.ofNullable(vacioANull(c.getNacionalidad())).map(ClienteServiceImpl::mayusculas).orElse(null));
    }

    /** Consulta dinamica: cada criterio presente agrega un filtro, y todos se combinan con "y". */
    private Specification<Cliente> construirFiltro(BuscarClienteRequest c, CriteriosNormalizados n) {
        Specification<Cliente> filtro = ClienteSpecs.todos();
        filtro = agregarSi(filtro, c.getId() != null, () -> ClienteSpecs.conId(c.getId()));
        filtro = agregarSi(filtro, n.curp() != null, () -> ClienteSpecs.conCurp(n.curp()));
        filtro = agregarSi(filtro, n.rfc() != null, () -> ClienteSpecs.conRfc(n.rfc()));
        filtro = agregarSi(filtro, n.correo() != null, () -> ClienteSpecs.conCorreo(n.correo()));
        filtro = agregarSi(filtro, n.cuenta() != null, () -> ClienteSpecs.conNumeroCuenta(n.cuenta()));
        filtro = agregarSi(filtro, n.sexo() != null, () -> ClienteSpecs.conSexo(n.sexo()));
        filtro = agregarSi(filtro, n.nacionalidad() != null, () -> ClienteSpecs.conNacionalidad(n.nacionalidad()));
        filtro = agregarSi(filtro, c.getActivo() != null, () -> ClienteSpecs.conActivo(c.getActivo()));
        filtro = agregarSi(filtro, c.getFechaRegistroDesde() != null,
                () -> ClienteSpecs.registradoDesde(c.getFechaRegistroDesde()));
        filtro = agregarSi(filtro, c.getFechaRegistroHasta() != null,
                () -> ClienteSpecs.registradoHasta(c.getFechaRegistroHasta()));
        if (n.nombre() != null) {
            // Todas las palabras escritas deben aparecer en el nombre completo, sin importar acentos ni mayusculas.
            for (String palabra : palabrasDeBusqueda(n.nombre())) {
                filtro = filtro.and(ClienteSpecs.nombreContiene(palabra));
            }
        }
        return filtro;
    }

    private static Specification<Cliente> agregarSi(Specification<Cliente> base, boolean aplica,
                                                    Supplier<Specification<Cliente>> filtro) {
        return aplica ? base.and(filtro.get()) : base;
    }

    private boolean sinCriterios(BuscarClienteRequest c) {
        return c.getId() == null && vacioANull(c.getNombre()) == null && vacioANull(c.getCurp()) == null
                && vacioANull(c.getRfc()) == null && vacioANull(c.getCorreoElectronico()) == null
                && vacioANull(c.getNumeroCuenta()) == null && vacioANull(c.getSexo()) == null
                && vacioANull(c.getNacionalidad()) == null && c.getActivo() == null
                && c.getFechaRegistroDesde() == null && c.getFechaRegistroHasta() == null;
    }

    /** Palabras del nombre buscado, en minusculas, sin acentos y solo con letras (nunca llegan comodines al LIKE). */
    private List<String> palabrasDeBusqueda(String nombre) {
        List<String> palabras = new ArrayList<>();
        for (String palabra : sinAcentos(nombre).split("\\s+")) {
            String limpia = palabra.replaceAll("[^a-z]", "");
            if (!limpia.isEmpty()) {
                palabras.add(limpia);
            }
        }
        return palabras;
    }

    private String describirCriterios(BuscarClienteRequest c, CriteriosNormalizados n) {
        List<String> partes = new ArrayList<>();
        if (c.getId() != null) partes.add("id=" + c.getId());
        if (n.nombre() != null) partes.add("nombre='" + n.nombre() + "'");
        if (n.curp() != null) partes.add("curp='" + n.curp() + "'");
        if (n.rfc() != null) partes.add("rfc='" + n.rfc() + "'");
        if (n.correo() != null) partes.add("correoElectronico='" + n.correo() + "'");
        if (n.cuenta() != null) partes.add("numeroCuenta='" + n.cuenta() + "'");
        if (n.sexo() != null) partes.add("sexo='" + n.sexo() + "'");
        if (n.nacionalidad() != null) partes.add("nacionalidad='" + n.nacionalidad() + "'");
        if (c.getActivo() != null) partes.add("activo=" + c.getActivo());
        if (c.getFechaRegistroDesde() != null) partes.add("fechaRegistroDesde=" + c.getFechaRegistroDesde());
        if (c.getFechaRegistroHasta() != null) partes.add("fechaRegistroHasta=" + c.getFechaRegistroHasta());
        return String.join(", ", partes);
    }

    // -------------------------------------------------------------- Actualizar

    @Override
    @Transactional
    public ClienteResponse actualizaCliente(ActualizaClienteRequest request) {
        Integer id = request.getId();
        Cliente cliente = Optional.ofNullable(id)
                .flatMap(clienteRepository::findById)
                .orElseThrow(() -> new ClienteNoEncontradoException(MSG_CLIENTE_NO_EXISTE + id));

        // El correo es unico: se valida que no lo use otro cliente antes de asignarlo
        Optional.ofNullable(request.getCorreoElectronico())
                .map(ClienteServiceImpl::minusculas)
                .ifPresent(correoNuevo -> {
                    clienteRepository.findByCorreoElectronico(correoNuevo)
                            .filter(otro -> !otro.getId().equals(cliente.getId()))
                            .ifPresent(otro -> {
                                throw new CorreoDuplicadoException(correoNuevo);
                            });
                    cliente.setCorreoElectronico(correoNuevo);
                });

        // El telefono movil es unico: se valida que no pertenezca a otra cuenta
        Optional.ofNullable(request.getTelefonoMovil())
                .map(ClienteServiceImpl::limpiar)
                .ifPresent(telefonoNuevo -> {
                    clienteRepository.findByTelefonoMovil(telefonoNuevo)
                            .filter(otro -> !otro.getId().equals(cliente.getId()))
                            .ifPresent(otro -> {
                                throw new TelefonoDuplicadoException(telefonoNuevo);
                            });
                    cliente.setTelefonoMovil(telefonoNuevo);
                });

        // Solo se asigna lo que viene en la peticion (null = campo omitido = no se toca).
        // CURP, RFC, sexo, fecha de nacimiento y numero de cuenta nunca se modifican (regla de negocio).
        aplicar(request.getNombre(), ClienteServiceImpl::limpiar, cliente::setNombre);
        aplicar(request.getSegundoNombre(), ClienteServiceImpl::vacioANull, cliente::setSegundoNombre);
        aplicar(request.getApellidoPaterno(), ClienteServiceImpl::limpiar, cliente::setApellidoPaterno);
        aplicar(request.getApellidoMaterno(), ClienteServiceImpl::limpiar, cliente::setApellidoMaterno);
        aplicar(request.getNacionalidad(), ClienteServiceImpl::mayusculas, cliente::setNacionalidad);
        aplicar(request.getEstadoCivil(), ClienteServiceImpl::limpiar, cliente::setEstadoCivil);
        aplicar(request.getTelefonoMovil(), UnaryOperator.identity(), cliente::setTelefonoMovil);
        aplicar(request.getTelefonoAlternativo(), ClienteServiceImpl::vacioANull, cliente::setTelefonoAlternativo);
        aplicar(request.getOcupacion(), ClienteServiceImpl::vacioANull, cliente::setOcupacion);
        aplicar(request.getEmpresa(), ClienteServiceImpl::vacioANull, cliente::setEmpresa);
        Optional.ofNullable(request.getIngresoMensual()).ifPresent(cliente::setIngresoMensual);
        clienteRepository.save(cliente);

        domicilioRepository.findByClienteId(cliente.getId()).ifPresent(domicilio -> {
            aplicar(request.getCalle(), ClienteServiceImpl::limpiar, domicilio::setCalle);
            aplicar(request.getNumeroExterior(), ClienteServiceImpl::limpiar, domicilio::setNumeroExterior);
            aplicar(request.getNumeroInterior(), ClienteServiceImpl::vacioANull, domicilio::setNumeroInterior);
            aplicar(request.getColonia(), ClienteServiceImpl::limpiar, domicilio::setColonia);
            aplicar(request.getMunicipio(), ClienteServiceImpl::limpiar, domicilio::setMunicipio);
            aplicar(request.getEstado(), ClienteServiceImpl::limpiar, domicilio::setEstado);
            aplicar(request.getCodigoPostal(), UnaryOperator.identity(), domicilio::setCodigoPostal);
            aplicar(request.getPais(), ClienteServiceImpl::mayusculas, domicilio::setPais);
            domicilioRepository.save(domicilio);
        });

        return aResponse(cliente, cuentaDe(cliente));
    }

    /** Si el valor viene, lo transforma y lo asigna; si no viene (null), no hace nada. */
    private static void aplicar(String valor, UnaryOperator<String> transformacion, Consumer<String> asignar) {
        Optional.ofNullable(valor).ifPresent(v -> asignar.accept(transformacion.apply(v)));
    }

    // ------------------------------------------------------------- Baja logica

    @Override
    @Transactional
    public GenericResponse bajaLogica(Integer id) {
        validarId(id);
        Cliente cliente = clienteRepository.findById(id)
                .orElseThrow(() -> new ClienteNoEncontradoException(MSG_CLIENTE_NO_EXISTE + id));
        if (Boolean.FALSE.equals(cliente.getActivo())) {
            throw new ValidacionNegocioException("El cliente con id " + id + " ya se encuentra dado de baja");
        }
        cliente.setActivo(false);
        clienteRepository.save(cliente);

        cuentaRepository.findByClienteId(cliente.getId()).ifPresent(cuenta -> {
            cuenta.setEstatus("INACTIVA");
            cuentaRepository.save(cuenta);
        });

        return GenericResponse.exito("Cliente desactivado correctamente");
    }

    // ---------------------------------------------------------------- Auxiliares

    private void validarId(Integer id) {
        if (id == null || id <= 0) {
            throw new ValidacionNegocioException("El id del cliente debe ser un numero entero positivo");
        }
    }

    private void validarMayoriaDeEdad(LocalDate fechaNacimiento) {
        int edad = Period.between(fechaNacimiento, LocalDate.now(ZoneId.systemDefault())).getYears();
        if (edad < EDAD_MINIMA) {
            throw new ValidacionNegocioException("El cliente debe ser mayor de edad (18 anos o mas)");
        }
    }

    private void validarUnicidad(String curp, String rfc, String correo, String telefono) {
        clienteRepository.findByCurp(curp)
                .ifPresent(c -> { throw new CurpDuplicadaException(curp); });
        clienteRepository.findByRfc(rfc)
                .ifPresent(c -> { throw new RfcDuplicadoException(rfc); });
        clienteRepository.findByCorreoElectronico(correo)
                .ifPresent(c -> { throw new CorreoDuplicadoException(correo); });
        if (telefono != null && !telefono.isBlank()) {
            clienteRepository.findByTelefonoMovil(telefono)
                    .ifPresent(c -> { throw new TelefonoDuplicadoException(telefono); });
        }
    }

    private String generarNumeroCuentaUnico() {
        String numeroCuenta;
        do {
            numeroCuenta = GeneradorNumeroCuenta.generar();
        } while (cuentaRepository.findByNumeroCuenta(numeroCuenta).isPresent());
        return numeroCuenta;
    }

    private Cuenta cuentaDe(Cliente cliente) {
        return cuentaRepository.findByClienteId(cliente.getId()).orElse(null);
    }

    private static String sinAcentos(String texto) {
        return Normalizer.normalize(texto, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT)
                .trim();
    }

    private static String limpiar(String valor) {
        return valor == null ? null : valor.trim();
    }

    private static String vacioANull(String valor) {
        if (valor == null) return null;
        String limpio = valor.trim();
        return limpio.isEmpty() ? null : limpio;
    }

    private static String mayusculas(String valor) {
        return valor == null ? null : valor.trim().toUpperCase(Locale.ROOT);
    }

    private static String minusculas(String valor) {
        return valor == null ? null : valor.trim().toLowerCase(Locale.ROOT);
    }

    private ClienteResponse aResponse(Cliente cliente, Cuenta cuenta) {
        return new ClienteResponse(
                cliente.getId(), cliente.getNombre(), cliente.getSegundoNombre(),
                cliente.getApellidoPaterno(), cliente.getApellidoMaterno(), cliente.getFechaNacimiento(),
                cliente.getCurp(), cliente.getRfc(), cliente.getSexo(), cliente.getNacionalidad(),
                cliente.getEstadoCivil(), cliente.getCorreoElectronico(), cliente.getTelefonoMovil(),
                cliente.getTelefonoAlternativo(), cliente.getOcupacion(), cliente.getEmpresa(),
                cliente.getIngresoMensual(), cliente.getActivo(), cliente.getFechaRegistro(),
                cuenta != null ? cuenta.getNumeroCuenta() : null,
                cuenta != null ? cuenta.getSaldo() : null,
                cuenta != null ? cuenta.getEstatus() : null
        );
    }
}