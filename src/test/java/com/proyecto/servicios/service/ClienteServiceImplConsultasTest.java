package com.proyecto.servicios.service;

import com.proyecto.servicios.entity.sf.Cliente;
import com.proyecto.servicios.entity.sf.Cuenta;
import com.proyecto.servicios.entity.sf.Domicilio;
import com.proyecto.servicios.exception.clientes.ClienteNoEncontradoException;
import com.proyecto.servicios.exception.clientes.CorreoDuplicadoException;
import com.proyecto.servicios.exception.clientes.ValidacionNegocioException;
import com.proyecto.servicios.model.ActualizaClienteRequest;
import com.proyecto.servicios.model.BuscarClienteRequest;
import com.proyecto.servicios.model.ClienteResponse;
import com.proyecto.servicios.model.GenericResponse;
import com.proyecto.servicios.repositorys.sf.ClienteRepository;
import com.proyecto.servicios.repositorys.sf.CuentaRepository;
import com.proyecto.servicios.repositorys.sf.DomicilioRepository;
import com.proyecto.servicios.service.Impl.ClienteServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ClienteServiceImplConsultasTest {

    @Mock
    private ClienteRepository clienteRepository;
    @Mock
    private DomicilioRepository domicilioRepository;
    @Mock
    private CuentaRepository cuentaRepository;

    private ClienteServiceImpl service;

    @BeforeEach
    void preparar() {
        service = new ClienteServiceImpl(clienteRepository, domicilioRepository, cuentaRepository);
    }

    private Cliente cliente(int id, boolean activo) {
        Cliente c = new Cliente();
        c.setId(id);
        c.setNombre("Juana");
        c.setApellidoPaterno("Camarillo");
        c.setApellidoMaterno("Olaez");
        c.setCorreoElectronico("juana" + id + "@example.com");
        c.setActivo(activo);
        return c;
    }

    private Cuenta cuenta(Cliente cliente) {
        Cuenta cuenta = new Cuenta();
        cuenta.setCliente(cliente);
        cuenta.setNumeroCuenta("1234567890123456");
        cuenta.setSaldo(100.0);
        cuenta.setEstatus("ACTIVA");
        return cuenta;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private void busquedaDevuelve(List<Cliente> resultado) {
        when(clienteRepository.findAll(any(Specification.class), any(Sort.class))).thenReturn(resultado);
    }

    // ------------------------------------------------------------ consultas

    @Test
    void obtenerPorId_devuelveClienteConSuCuenta() {
        Cliente c = cliente(1, true);
        when(clienteRepository.findById(1)).thenReturn(Optional.of(c));
        when(cuentaRepository.findByClienteId(1)).thenReturn(Optional.of(cuenta(c)));

        ClienteResponse r = service.obtenerPorId(1);

        assertEquals("Juana", r.getNombre());
        assertEquals("1234567890123456", r.getNumeroCuenta());
        assertEquals(100.0, r.getSaldo());
        assertEquals("ACTIVA", r.getEstatusCuenta());
    }

    @Test
    void obtenerPorId_idInvalido_lanzaValidacion() {
        assertThrows(ValidacionNegocioException.class, () -> service.obtenerPorId(null));
        assertThrows(ValidacionNegocioException.class, () -> service.obtenerPorId(0));
        assertThrows(ValidacionNegocioException.class, () -> service.obtenerPorId(-3));
    }

    @Test
    void obtenerTodos_incluyeClientesSinCuenta() {
        Cliente conCuenta = cliente(1, true);
        Cliente sinCuenta = cliente(2, true);
        when(clienteRepository.findAll()).thenReturn(List.of(conCuenta, sinCuenta));
        when(cuentaRepository.findByClienteId(1)).thenReturn(Optional.of(cuenta(conCuenta)));
        when(cuentaRepository.findByClienteId(2)).thenReturn(Optional.empty());

        List<ClienteResponse> lista = service.obtenerTodos();

        assertEquals(2, lista.size());
        assertEquals("1234567890123456", lista.get(0).getNumeroCuenta());
        assertNull(lista.get(1).getNumeroCuenta());
        assertNull(lista.get(1).getSaldo());
    }

    // -------------------------------------------------------------- buscar

    @Test
    void buscar_sinCriterios_lanzaValidacion() {
        BuscarClienteRequest vacio = new BuscarClienteRequest();
        BuscarClienteRequest soloEspacios = new BuscarClienteRequest();
        soloEspacios.setNombre("   ");
        soloEspacios.setCurp("");

        assertThrows(ValidacionNegocioException.class, () -> service.buscar(null));
        assertThrows(ValidacionNegocioException.class, () -> service.buscar(vacio));
        assertThrows(ValidacionNegocioException.class, () -> service.buscar(soloEspacios));
    }

    @Test
    void buscar_conTodosLosCriterios_devuelveCoincidencias() {
        Cliente c = cliente(1, true);
        busquedaDevuelve(List.of(c));
        when(cuentaRepository.findByClienteId(1)).thenReturn(Optional.of(cuenta(c)));

        BuscarClienteRequest criterios = new BuscarClienteRequest();
        criterios.setId(1);
        criterios.setNombre("  José   Pérez ");
        criterios.setCurp(" caoj950518mgtmlq08 ");
        criterios.setRfc(" caoj950518ab9 ");
        criterios.setCorreoElectronico(" JUANA@Example.com ");
        criterios.setNumeroCuenta("1234567890123456");
        criterios.setSexo("m");
        criterios.setNacionalidad("mx");
        criterios.setActivo(true);
        criterios.setFechaRegistroDesde(LocalDate.of(2026, 1, 1));
        criterios.setFechaRegistroHasta(LocalDate.of(2026, 12, 31));

        List<ClienteResponse> resultado = service.buscar(criterios);

        assertEquals(1, resultado.size());
        assertEquals(1, resultado.get(0).getId());
    }

    @Test
    void buscar_conUnSoloCriterio_funciona() {
        Cliente c = cliente(2, true);
        busquedaDevuelve(List.of(c));

        BuscarClienteRequest criterios = new BuscarClienteRequest();
        criterios.setActivo(false);

        assertEquals(1, service.buscar(criterios).size());
    }

    @Test
    void buscar_sinResultados_lanzaNoEncontradoYDescribeLosCriterios() {
        busquedaDevuelve(List.of());
        BuscarClienteRequest criterios = new BuscarClienteRequest();
        criterios.setId(9);
        criterios.setNombre("Maria");
        criterios.setCurp("caoj950518mgtmlq08");
        criterios.setRfc("caoj950518ab9");
        criterios.setCorreoElectronico("A@B.com");
        criterios.setNumeroCuenta("1234567890123456");
        criterios.setSexo("m");
        criterios.setNacionalidad("mx");
        criterios.setActivo(true);
        criterios.setFechaRegistroDesde(LocalDate.of(2026, 1, 1));
        criterios.setFechaRegistroHasta(LocalDate.of(2026, 2, 1));

        ClienteNoEncontradoException ex = assertThrows(ClienteNoEncontradoException.class,
                () -> service.buscar(criterios));

        String mensaje = ex.getMessage();
        assertTrue(mensaje.contains("id=9"));
        assertTrue(mensaje.contains("nombre='Maria'"));
        assertTrue(mensaje.contains("curp='CAOJ950518MGTMLQ08'"));
        assertTrue(mensaje.contains("rfc='CAOJ950518AB9'"));
        assertTrue(mensaje.contains("correoElectronico='a@b.com'"));
        assertTrue(mensaje.contains("numeroCuenta='1234567890123456'"));
        assertTrue(mensaje.contains("sexo='M'"));
        assertTrue(mensaje.contains("nacionalidad='MX'"));
        assertTrue(mensaje.contains("activo=true"));
        assertTrue(mensaje.contains("fechaRegistroDesde=2026-01-01"));
        assertTrue(mensaje.contains("fechaRegistroHasta=2026-02-01"));
    }

    // ----------------------------------------------------------- actualizar

    @Test
    void actualiza_clienteInexistente_lanzaNoEncontrado() {
        ActualizaClienteRequest sinId = new ActualizaClienteRequest();
        assertThrows(ClienteNoEncontradoException.class, () -> service.actualizaCliente(sinId));

        ActualizaClienteRequest inexistente = new ActualizaClienteRequest();
        inexistente.setId(99);
        when(clienteRepository.findById(99)).thenReturn(Optional.empty());
        assertThrows(ClienteNoEncontradoException.class, () -> service.actualizaCliente(inexistente));
    }

    @Test
    void actualiza_correoDeOtroCliente_lanzaDuplicado() {
        Cliente actual = cliente(1, true);
        Cliente otro = cliente(2, true);
        when(clienteRepository.findById(1)).thenReturn(Optional.of(actual));
        when(clienteRepository.findByCorreoElectronico("nuevo@mail.com")).thenReturn(Optional.of(otro));
        ActualizaClienteRequest request = new ActualizaClienteRequest();
        request.setId(1);
        request.setCorreoElectronico(" NUEVO@Mail.com ");

        assertThrows(CorreoDuplicadoException.class, () -> service.actualizaCliente(request));
        verify(clienteRepository, never()).save(any());
    }

    @Test
    void actualiza_mismoCorreoDelMismoCliente_esPermitido() {
        Cliente actual = cliente(1, true);
        when(clienteRepository.findById(1)).thenReturn(Optional.of(actual));
        when(clienteRepository.findByCorreoElectronico("juana1@example.com")).thenReturn(Optional.of(actual));
        ActualizaClienteRequest request = new ActualizaClienteRequest();
        request.setId(1);
        request.setCorreoElectronico("Juana1@example.com");

        ClienteResponse r = service.actualizaCliente(request);

        assertEquals("juana1@example.com", r.getCorreoElectronico());
    }

    @Test
    void actualiza_todosLosCampos_normalizaYGuardaClienteYDomicilio() {
        Cliente actual = cliente(1, true);
        Domicilio domicilio = new Domicilio();
        when(clienteRepository.findById(1)).thenReturn(Optional.of(actual));
        when(clienteRepository.findByCorreoElectronico("nuevo@mail.com")).thenReturn(Optional.empty());
        when(domicilioRepository.findByClienteId(1)).thenReturn(Optional.of(domicilio));

        ActualizaClienteRequest request = new ActualizaClienteRequest();
        request.setId(1);
        request.setNombre(" Maria ");
        request.setSegundoNombre("   ");
        request.setApellidoPaterno(" Lopez ");
        request.setApellidoMaterno(" Perez ");
        request.setNacionalidad("mx");
        request.setEstadoCivil(" Casada ");
        request.setCorreoElectronico(" NUEVO@Mail.com ");
        request.setTelefonoMovil("4779998888");
        request.setTelefonoAlternativo("");
        request.setOcupacion(" Ingeniera ");
        request.setEmpresa("");
        request.setIngresoMensual(20000.0);
        request.setCalle(" Juarez ");
        request.setNumeroExterior(" 12 ");
        request.setNumeroInterior("");
        request.setColonia(" Centro ");
        request.setMunicipio(" Leon ");
        request.setEstado(" Guanajuato ");
        request.setCodigoPostal("37000");
        request.setPais("mx");

        ClienteResponse r = service.actualizaCliente(request);

        assertEquals("Maria", actual.getNombre());
        assertNull(actual.getSegundoNombre());
        assertEquals("MX", actual.getNacionalidad());
        assertEquals("nuevo@mail.com", actual.getCorreoElectronico());
        assertEquals("Ingeniera", actual.getOcupacion());
        assertNull(actual.getEmpresa());
        assertEquals(20000.0, actual.getIngresoMensual());
        assertEquals("Juarez", domicilio.getCalle());
        assertNull(domicilio.getNumeroInterior());
        assertEquals("MX", domicilio.getPais());
        assertEquals("Maria", r.getNombre());
        verify(clienteRepository).save(actual);
        verify(domicilioRepository).save(domicilio);
    }

    @Test
    void actualiza_soloConId_noCambiaNada_yNoTocaDomicilioInexistente() {
        Cliente actual = cliente(1, true);
        when(clienteRepository.findById(1)).thenReturn(Optional.of(actual));
        when(domicilioRepository.findByClienteId(1)).thenReturn(Optional.empty());
        ActualizaClienteRequest request = new ActualizaClienteRequest();
        request.setId(1);

        ClienteResponse r = service.actualizaCliente(request);

        assertEquals("Juana", r.getNombre());
        verify(domicilioRepository, never()).save(any());
    }

    // ------------------------------------------------------------ baja logica

    @Test
    void bajaLogica_idInvalido_noExiste_yaDadoDeBaja() {
        assertThrows(ValidacionNegocioException.class, () -> service.bajaLogica(null));
        assertThrows(ValidacionNegocioException.class, () -> service.bajaLogica(0));

        when(clienteRepository.findById(50)).thenReturn(Optional.empty());
        assertThrows(ClienteNoEncontradoException.class, () -> service.bajaLogica(50));

        when(clienteRepository.findById(2)).thenReturn(Optional.of(cliente(2, false)));
        assertThrows(ValidacionNegocioException.class, () -> service.bajaLogica(2));
    }

    @Test
    void bajaLogica_clienteSinCuenta_loDesactivaDeTodasFormas() {
        Cliente c = cliente(3, true);
        when(clienteRepository.findById(3)).thenReturn(Optional.of(c));
        when(cuentaRepository.findByClienteId(3)).thenReturn(Optional.empty());

        GenericResponse r = service.bajaLogica(3);

        assertEquals(0, r.getCodigo());
        assertFalse(c.getActivo());
        verify(cuentaRepository, never()).save(any());
    }
}