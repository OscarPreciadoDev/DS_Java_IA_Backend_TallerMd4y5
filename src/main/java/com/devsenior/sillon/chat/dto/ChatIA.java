package com.devsenior.sillon.chat.dto;

import tools.jackson.databind.JsonNode;

public record ChatIA(

        JsonNode respuesta,
        JsonNode escalar

) {
}