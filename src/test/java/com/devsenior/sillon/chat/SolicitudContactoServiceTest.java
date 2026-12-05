package com.devsenior.sillon.chat;

import com.devsenior.sillon.chat.dto.ChatRequest;
import com.devsenior.sillon.chat.dto.SolicitudResponse;
import com.devsenior.sillon.chat.dto.TurnoChat;
import com.devsenior.sillon.chat.dto.SolicitudMapper;

import com.devsenior.sillon.compartido.excepciones.RecursoNoEncontradoException;
import com.devsenior.sillon.compartido.excepciones.ReglaNegocioException;

import com.devsenior.sillon.salon.Salon;
import com.devsenior.sillon.salon.SalonRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SolicitudContactoServiceTest {

    private SolicitudContactoRepository solicitudRepository;
    private SalonRepository salonRepository;
    private SolicitudContactoService solicitudService;

    private Clock clock;
    private Salon salon;

    private static final Long SALON_ID = 1L;
    private static final Long SOLICITUD_ID = 10L;

    @BeforeEach
    void configurar() {

        solicitudRepository =
                mock(SolicitudContactoRepository.class);

        salonRepository = mock(SalonRepository.class);

        clock = Clock.fixed(
                Instant.parse("2026-12-05T15:00:00Z"),
                ZoneId.of("America/Bogota")
        );

        salon = mock(Salon.class);

        solicitudService = new SolicitudContactoService(
                solicitudRepository,
                salonRepository,
                new SolicitudMapper(),
                clock
        );
    }

    // T13

    @Test
    void debeCrearSolicitudPendiente() {

        prepararCreacion();

        ChatRequest request = crearRequest(
                List.of(
                        new TurnoChat(
                                RolTurno.CLIENTE,
                                "Quiero reservar una cita."
                        )
                )
        );

        Long id = solicitudService.crearSolicitud(
                SALON_ID,
                request,
                MotivoSolicitud.PEDIDO_POR_IA
        );

        SolicitudContacto solicitud =
                capturarSolicitudGuardada();

        assertEquals(SOLICITUD_ID, id);

        assertEquals(
                "Juliana",
                solicitud.getClienteNombre()
        );

        assertEquals(
                "3154445566",
                solicitud.getClienteContacto()
        );

        assertEquals(
                "Quiero reservar una cita.",
                solicitud.getMensajes()
        );

        assertEquals(
                EstadoSolicitud.PENDIENTE,
                solicitud.getEstado()
        );

        assertEquals(
                MotivoSolicitud.PEDIDO_POR_IA,
                solicitud.getMotivo()
        );

        assertEquals(salon, solicitud.getSalon());

        assertEquals(
                LocalDateTime.now(clock),
                solicitud.getFechaCreacion()
        );
    }

    // T14

    @Test
    void debeGuardarUnicamenteMensajesDelCliente() {

        prepararCreacion();

        ChatRequest request = crearRequest(
                List.of(
                        new TurnoChat(
                                RolTurno.CLIENTE,
                                "Hola"
                        ),
                        new TurnoChat(
                                RolTurno.ASISTENTE,
                                "¿En qué puedo ayudarle?"
                        ),
                        new TurnoChat(
                                RolTurno.CLIENTE,
                                "Quiero reservar."
                        )
                )
        );

        solicitudService.crearSolicitud(
                SALON_ID,
                request,
                MotivoSolicitud.PEDIDO_POR_IA
        );

        SolicitudContacto solicitud =
                capturarSolicitudGuardada();

        assertEquals(
                "Hola\nQuiero reservar.",
                solicitud.getMensajes()
        );

        assertFalse(
                solicitud.getMensajes()
                        .contains("¿En qué puedo ayudarle?")
        );
    }

    // T15

    @Test
    void debeConservarLosUltimosDosMilCaracteres() {

        prepararCreacion();

        List<TurnoChat> historial = List.of(
                new TurnoChat(
                        RolTurno.CLIENTE,
                        "A".repeat(500)
                ),
                new TurnoChat(
                        RolTurno.CLIENTE,
                        "B".repeat(500)
                ),
                new TurnoChat(
                        RolTurno.CLIENTE,
                        "C".repeat(500)
                ),
                new TurnoChat(
                        RolTurno.CLIENTE,
                        "D".repeat(500)
                ),
                new TurnoChat(
                        RolTurno.CLIENTE,
                        "E".repeat(500)
                )
        );

        ChatRequest request = crearRequest(historial);

        solicitudService.crearSolicitud(
                SALON_ID,
                request,
                MotivoSolicitud.PEDIDO_POR_IA
        );

        SolicitudContacto solicitud =
                capturarSolicitudGuardada();

        String mensajesCompletos = String.join(
                "\n",
                "A".repeat(500),
                "B".repeat(500),
                "C".repeat(500),
                "D".repeat(500),
                "E".repeat(500)
        );

        String esperado = mensajesCompletos.substring(
                mensajesCompletos.length() - 2000
        );

        assertEquals(
                2000,
                solicitud.getMensajes().length()
        );

        assertEquals(
                esperado,
                solicitud.getMensajes()
        );
    }

    // T16

    @Test
    void debeListarSolicitudesDelSalon() {

        SolicitudContacto antigua = crearSolicitud(10L);

        antigua.setFechaCreacion(
                LocalDateTime.now(clock).minusHours(1)
        );

        SolicitudContacto reciente = crearSolicitud(11L);

        when(solicitudRepository
                .findBySalonIdOrderByFechaCreacionDesc(
                        SALON_ID
                ))
                .thenReturn(List.of(reciente, antigua));

        List<SolicitudResponse> resultado =
                solicitudService.listarSolicitudes(
                        SALON_ID
                );

        assertEquals(2, resultado.size());
        assertEquals(11L, resultado.get(0).id());
        assertEquals(10L, resultado.get(1).id());

        assertTrue(
                resultado.get(0).fechaCreacion()
                        .isAfter(
                                resultado.get(1).fechaCreacion()
                        )
        );

        verify(solicitudRepository)
                .findBySalonIdOrderByFechaCreacionDesc(
                        SALON_ID
                );
    }

    // T17

    @Test
    void debeMarcarSolicitudComoAtendida() {

        SolicitudContacto solicitud =
                crearSolicitud(SOLICITUD_ID);

        when(solicitudRepository
                .findSolicitudContactoByIdAndSalonId(
                        SOLICITUD_ID,
                        SALON_ID
                ))
                .thenReturn(Optional.of(solicitud));

        when(solicitudRepository.save(solicitud))
                .thenReturn(solicitud);

        SolicitudResponse resultado =
                solicitudService.marcarAtendida(
                        SALON_ID,
                        SOLICITUD_ID
                );

        assertEquals(
                EstadoSolicitud.ATENDIDA,
                solicitud.getEstado()
        );

        assertEquals(
                EstadoSolicitud.ATENDIDA,
                resultado.estado()
        );

        assertEquals(
                SOLICITUD_ID,
                resultado.id()
        );

        verify(solicitudRepository, times(1))
                .save(solicitud);
    }

    // T18

    @Test
    void debeRechazarSolicitudYaAtendida() {

        SolicitudContacto solicitud =
                crearSolicitud(SOLICITUD_ID);

        solicitud.setEstado(EstadoSolicitud.ATENDIDA);

        when(solicitudRepository
                .findSolicitudContactoByIdAndSalonId(
                        SOLICITUD_ID,
                        SALON_ID
                ))
                .thenReturn(Optional.of(solicitud));

        assertThrows(
                ReglaNegocioException.class,
                () -> solicitudService.marcarAtendida(
                        SALON_ID,
                        SOLICITUD_ID
                )
        );

        verify(solicitudRepository, never())
                .save(any(SolicitudContacto.class));

        assertEquals(
                EstadoSolicitud.ATENDIDA,
                solicitud.getEstado()
        );
    }

    // T19

    @Test
    void debeRechazarSolicitudInexistenteOAjena() {

        when(solicitudRepository
                .findSolicitudContactoByIdAndSalonId(
                        SOLICITUD_ID,
                        SALON_ID
                ))
                .thenReturn(Optional.empty());

        assertThrows(
                RecursoNoEncontradoException.class,
                () -> solicitudService.marcarAtendida(
                        SALON_ID,
                        SOLICITUD_ID
                )
        );

        verify(solicitudRepository)
                .findSolicitudContactoByIdAndSalonId(
                        SOLICITUD_ID,
                        SALON_ID
                );

        verify(solicitudRepository, never())
                .save(any(SolicitudContacto.class));
    }

    // Métodos auxiliares

    private void prepararCreacion() {

        when(salonRepository.findById(SALON_ID))
                .thenReturn(Optional.of(salon));

        when(solicitudRepository.save(
                any(SolicitudContacto.class)
        )).thenAnswer(invocacion -> {

            SolicitudContacto solicitud =
                    invocacion.getArgument(0);

            solicitud.setId(SOLICITUD_ID);

            return solicitud;
        });
    }

    private SolicitudContacto capturarSolicitudGuardada() {

        ArgumentCaptor<SolicitudContacto> captor =
                ArgumentCaptor.forClass(
                        SolicitudContacto.class
                );

        verify(solicitudRepository, times(1))
                .save(captor.capture());

        return captor.getValue();
    }

    private ChatRequest crearRequest(
            List<TurnoChat> historial) {

        return new ChatRequest(
                "Juliana",
                "3154445566",
                historial
        );
    }

    private SolicitudContacto crearSolicitud(Long id) {

        SolicitudContacto solicitud =
                new SolicitudContacto(
                        "Juliana",
                        "3154445566",
                        "Quiero reservar.",
                        MotivoSolicitud.PEDIDO_POR_IA,
                        salon,
                        LocalDateTime.now(clock)
                );

        solicitud.setId(id);

        return solicitud;
    }
}