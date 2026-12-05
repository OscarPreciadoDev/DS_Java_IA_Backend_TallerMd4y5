package com.devsenior.sillon.ia;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

@Component
public class BibliotecaPrompts {

    private static final Pattern PATRON_VARIABLE =
            Pattern.compile("\\{\\{([a-zA-Z0-9_]+)\\}\\}");

    public String cargar(String nombre) {

        return cargar(nombre, Map.of());
    }

    public String cargar(
            String nombre,
            Map<String, String> variables) {

        String prompt = leerArchivo(nombre);

        validarPlantilla(nombre, prompt);

        Matcher matcher = PATRON_VARIABLE.matcher(prompt);

        StringBuilder resultado = new StringBuilder();

        while (matcher.find()) {

            String clave = matcher.group(1);

            String valor = variables.get(clave);

            if (valor == null) {

                throw new IllegalStateException(
                        "El prompt '" + nombre
                                + "' tiene variables sin reemplazar"
                );
            }

            matcher.appendReplacement(
                    resultado,
                    Matcher.quoteReplacement(valor)
            );
        }

        matcher.appendTail(resultado);

        return resultado.toString();
    }

    private void validarPlantilla(
            String nombre,
            String prompt) {

        String plantillaSinVariables =
                PATRON_VARIABLE.matcher(prompt)
                        .replaceAll("");

        if (plantillaSinVariables.contains("{{")) {

            throw new IllegalStateException(
                    "El prompt '" + nombre
                            + "' tiene variables sin reemplazar"
            );
        }
    }

    private String leerArchivo(String nombre) {

        ClassPathResource archivo =
                new ClassPathResource(
                        "prompts/" + nombre + ".txt"
                );

        try (InputStream entrada = archivo.getInputStream()) {

            return new String(
                    entrada.readAllBytes(),
                    StandardCharsets.UTF_8
            );

        } catch (IOException ex) {

            throw new IllegalStateException(
                    "No existe el prompt '" + nombre + "'",
                    ex
            );
        }
    }
}