package com.devsenior.sillon.chat.dto;

import com.devsenior.sillon.chat.SolicitudContacto;

import org.springframework.stereotype.Component;

@Component
public class SolicitudMapper {

    public SolicitudResponse toResponse(
            SolicitudContacto solicitud) {

        return new SolicitudResponse(
                solicitud.getId(),
                solicitud.getClienteNombre(),
                solicitud.getClienteContacto(),
                solicitud.getMensajes(),
                solicitud.getMotivo(),
                solicitud.getEstado(),
                solicitud.getFechaCreacion()
        );
    }
}