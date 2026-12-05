package com.devsenior.sillon.publico.dto;

public record DatosChatbot(
        Long salonId,
        String salon,
        String direccion,
        String horario,
        String catalogo
) {
}