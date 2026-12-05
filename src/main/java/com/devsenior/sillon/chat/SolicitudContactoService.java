package com.devsenior.sillon.chat;

import com.devsenior.sillon.chat.dto.ChatRequest;
import com.devsenior.sillon.chat.dto.SolicitudMapper;
import com.devsenior.sillon.chat.dto.SolicitudResponse;
import com.devsenior.sillon.chat.dto.TurnoChat;
import com.devsenior.sillon.compartido.excepciones.RecursoNoEncontradoException;
import com.devsenior.sillon.compartido.excepciones.ReglaNegocioException;
import com.devsenior.sillon.salon.Salon;
import com.devsenior.sillon.salon.SalonRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

@Service
public class SolicitudContactoService {

    private static final int MAX_CARACTERES_MENSAJES = 2000;

    private final SolicitudContactoRepository solicitudRepository;
    private final SalonRepository salonRepository;
    private final SolicitudMapper solicitudMapper;
    private final Clock clock;

    public SolicitudContactoService(
            SolicitudContactoRepository solicitudRepository,
            SalonRepository salonRepository,
            SolicitudMapper solicitudMapper,
            Clock clock) {

        this.solicitudRepository = solicitudRepository;
        this.salonRepository = salonRepository;
        this.solicitudMapper = solicitudMapper;
        this.clock = clock;
    }

    // Crear solicitud de contacto por escalamiento
    @Transactional
    public Long crearSolicitud(
            Long salonId,
            ChatRequest request,
            MotivoSolicitud motivo) {

        Salon salon = salonRepository.findById(salonId)
                .orElseThrow(() ->
                        new RecursoNoEncontradoException(
                                "Salón no encontrado"
                        ));

        String mensajes = construirMensajesCliente(
                request.historial()
        );

        SolicitudContacto solicitud = new SolicitudContacto(
                request.clienteNombre(),
                request.clienteContacto(),
                mensajes,
                motivo,
                salon,
                LocalDateTime.now(clock)
        );

        return solicitudRepository.save(solicitud).getId();
    }

    // Listar solicitudes del salón
    @Transactional(readOnly = true)
    public List<SolicitudResponse> listarSolicitudes(
            Long salonId) {

        return solicitudRepository
                .findBySalonIdOrderByFechaCreacionDesc(salonId)
                .stream()
                .map(solicitudMapper::toResponse)
                .toList();
    }

    // Marcar una solicitud como atendida
    @Transactional
    public SolicitudResponse marcarAtendida(
            Long salonId,
            Long solicitudId) {

        SolicitudContacto solicitud = solicitudRepository
                .findSolicitudContactoByIdAndSalonId(
                        solicitudId,
                        salonId
                )
                .orElseThrow(() ->
                        new RecursoNoEncontradoException(
                                "Solicitud de contacto no encontrada"
                        ));

        if (solicitud.getEstado() == EstadoSolicitud.ATENDIDA) {

            throw new ReglaNegocioException(
                    "La solicitud de contacto ya está atendida"
            );
        }

        solicitud.setEstado(EstadoSolicitud.ATENDIDA);

        return solicitudMapper.toResponse(
                solicitudRepository.save(solicitud)
        );
    }

    // Construir el historial de mensajes del cliente
    private String construirMensajesCliente(
            List<TurnoChat> historial) {

        String mensajes = historial.stream()
                .filter(turno -> turno.rol() == RolTurno.CLIENTE)
                .map(TurnoChat::texto)
                .collect(Collectors.joining("\n"));

        if (mensajes.length() > MAX_CARACTERES_MENSAJES) {

            int inicio = mensajes.length()
                    - MAX_CARACTERES_MENSAJES;

            if (Character.isLowSurrogate(mensajes.charAt(inicio))) {
                inicio++;
            }

            return mensajes.substring(inicio);
        }

        return mensajes;
    }
}