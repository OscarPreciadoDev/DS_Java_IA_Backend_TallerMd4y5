package com.devsenior.sillon.chat.dto;

import com.devsenior.sillon.chat.RolTurno;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record TurnoChat(
        @NotNull
        RolTurno rol,
        @NotBlank
        @Size(max = 500)
        String texto

) {
}
