package com.devsenior.sillon.chat;

import com.devsenior.sillon.chat.dto.SolicitudResponse;
import com.devsenior.sillon.seguridad.UsuarioPrincipal;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/solicitudes")
public class SolicitudController {

    private final SolicitudContactoService solicitudService;

    public SolicitudController(
            SolicitudContactoService solicitudService) {

        this.solicitudService = solicitudService;
    }

    // Listar solicitudes del salón

    @GetMapping
    public ResponseEntity<List<SolicitudResponse>> listarSolicitudes(
            @AuthenticationPrincipal UsuarioPrincipal usuario) {

        return ResponseEntity.ok(
                solicitudService.listarSolicitudes(
                        usuario.getSalonId()
                )
        );
    }

    // Marcar solicitud como atendida

    @PatchMapping("/{id}/atendida")
    public ResponseEntity<Void> marcarAtendida(
            @AuthenticationPrincipal UsuarioPrincipal usuario,
            @PathVariable Long id) {

        solicitudService.marcarAtendida(
                usuario.getSalonId(),
                id
        );

        return ResponseEntity.ok().build();
    }
}