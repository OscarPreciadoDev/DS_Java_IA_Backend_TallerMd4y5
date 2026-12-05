package com.devsenior.sillon.ia;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class BibliotecaPromptsTest {

    private BibliotecaPrompts bibliotecaPrompts;

    private static final String SALON =
            "Barbería La Navaja";

    private static final String CLIENTE =
            "Juliana";

    private static final String DATOS =
            "Servicio: Corte clásico (45 minutos)";

    private static final String DIRECCION =
            "Calle 10 #20-30, Medellín";

    private static final String HORARIO =
            "Lunes a sábado de 08:00 a 19:00";

    private static final String CATALOGO =
            "Corte clásico (45 minutos) - $35.000";

    @BeforeEach
    void configurar() {

        bibliotecaPrompts = new BibliotecaPrompts();
    }

    // BP01

    @Test
    void debeCargarPromptDeRecordatorio() {

        String prompt = bibliotecaPrompts.cargar(
                "recordatorio",
                variablesRecordatorio(CLIENTE, DATOS)
        );

        assertNotNull(prompt);
        assertFalse(prompt.isBlank());

        assertTrue(prompt.contains(SALON));
        assertTrue(prompt.contains(CLIENTE));
        assertTrue(prompt.contains(DATOS));

        assertFalse(prompt.contains("{{"));
    }

    // BP02

    @Test
    void debeCargarPromptDeChatbot() {

        String prompt = bibliotecaPrompts.cargar(
                "chatbot",
                variablesChatbot(CLIENTE)
        );

        assertNotNull(prompt);
        assertFalse(prompt.isBlank());

        assertTrue(prompt.contains(SALON));
        assertTrue(prompt.contains(CLIENTE));
        assertTrue(prompt.contains(DIRECCION));
        assertTrue(prompt.contains(HORARIO));
        assertTrue(prompt.contains(CATALOGO));

        assertFalse(prompt.contains("{{"));
    }

    // BP03

    @Test
    void debeRechazarVariableObligatoriaAusente() {

        Map<String, String> variables = Map.of(
                "salon", SALON,
                "cliente", CLIENTE
        );

        IllegalStateException excepcion =
                assertThrows(
                        IllegalStateException.class,
                        () -> bibliotecaPrompts.cargar(
                                "recordatorio",
                                variables
                        )
                );

        assertTrue(
                excepcion.getMessage()
                        .contains("variables sin reemplazar")
        );
    }

    // BP04

    @Test
    void debeRechazarPromptInexistente() {

        IllegalStateException excepcion =
                assertThrows(
                        IllegalStateException.class,
                        () -> bibliotecaPrompts.cargar(
                                "prompt-inexistente"
                        )
                );

        assertTrue(
                excepcion.getMessage()
                        .contains("No existe el prompt")
        );
    }

    // BP05

    @Test
    void debeConservarLlavesEnValorDeVariable() {

        String cliente = "Juliana {{";

        String prompt = bibliotecaPrompts.cargar(
                "chatbot",
                variablesChatbot(cliente)
        );

        assertTrue(
                prompt.contains(
                        "Nombre del cliente: Juliana {{"
                )
        );
    }

    // BP06

    @Test
    void noDebeInterpretarValoresComoNuevasVariables() {

        String cliente = "Juliana {{salon}}";

        String prompt = bibliotecaPrompts.cargar(
                "chatbot",
                variablesChatbot(cliente)
        );

        assertTrue(
                prompt.contains(
                        "Nombre del cliente: Juliana {{salon}}"
                )
        );

        assertFalse(
                prompt.contains(
                        "Nombre del cliente: Juliana " + SALON
                )
        );
    }

    // BP07

    @Test
    void debeConservarSimboloDeMoneda() {

        String datos = "Valor: $35.000";

        String prompt = bibliotecaPrompts.cargar(
                "recordatorio",
                variablesRecordatorio(CLIENTE, datos)
        );

        assertTrue(
                prompt.contains("Valor: $35.000")
        );
    }

    // BP08

    @Test
    void debeConservarBarrasInvertidas() {

        String cliente = "Juliana\\Prueba";

        String prompt = bibliotecaPrompts.cargar(
                "chatbot",
                variablesChatbot(cliente)
        );

        assertTrue(
                prompt.contains(
                        "Nombre del cliente: Juliana\\Prueba"
                )
        );
    }

    // BP09

    @Test
    void debeSustituirTodasLasVariablesRepetidas() {

        String prompt = bibliotecaPrompts.cargar(
                "recordatorio",
                variablesRecordatorio(CLIENTE, DATOS)
        );

        assertTrue(
                prompt.contains(
                        "asistente de comunicación del salón "
                                + SALON
                )
        );

        assertTrue(
                prompt.contains(
                        "equipo del salón " + SALON
                )
        );

        assertFalse(prompt.contains("{{salon}}"));
    }

    // BP10

    @Test
    void debeRechazarPlantillaConVariableIncompleta() {

        Map<String, String> variables = Map.of(
                "salon", SALON,
                "cliente", CLIENTE
        );

        IllegalStateException excepcion =
                assertThrows(
                        IllegalStateException.class,
                        () -> bibliotecaPrompts.cargar(
                                "prueba-incompleta",
                                variables
                        )
                );

        assertTrue(
                excepcion.getMessage()
                        .contains("variables sin reemplazar")
        );
    }

    // Métodos auxiliares

    private Map<String, String> variablesRecordatorio(
            String cliente,
            String datos) {

        return Map.of(
                "salon", SALON,
                "cliente", cliente,
                "datos", datos
        );
    }

    private Map<String, String> variablesChatbot(
            String cliente) {

        return Map.of(
                "salon", SALON,
                "direccion", DIRECCION,
                "horario", HORARIO,
                "catalogo", CATALOGO,
                "cliente", cliente
        );
    }
}