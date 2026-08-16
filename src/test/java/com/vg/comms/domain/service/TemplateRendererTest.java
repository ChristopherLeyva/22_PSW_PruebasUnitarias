package com.vg.comms.domain.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

@DisplayName("TemplateRenderer (dominio)")
class TemplateRendererTest {

    private final TemplateRenderer renderer = new TemplateRenderer();

    @Test
    @DisplayName("Caso positivo: reemplaza una variable con su valor")
    void render_shouldReplaceSingleVariable() {
        assertEquals("Hola Carlos", renderer.render("Hola {nombre}", Map.of("nombre", "Carlos")));
    }

    @Test
    @DisplayName("Caso positivo: reemplaza varias variables a la vez")
    void render_shouldReplaceMultipleVariables() {
        assertEquals("Hola Ana, curso Aula 3",
                renderer.render("{saludo} {nombre}, curso {curso}",
                        Map.of("saludo", "Hola", "nombre", "Ana", "curso", "Aula 3")));
    }

    @Test
    @DisplayName("Caso negativo: conserva el placeholder cuando falta la variable")
    void render_shouldKeepPlaceholderWhenVariableMissing() {
        assertEquals("Hola {nombre}", renderer.render("Hola {nombre}", Map.of()));
    }

    @Test
    @DisplayName("Caso negativo: no reemplaza texto sin llaves")
    void render_shouldNotReplaceTextWithoutBraces() {
        assertEquals("Hola nombre", renderer.render("Hola nombre", Map.of("nombre", "Carlos")));
    }

    @Test
    @DisplayName("Caso excepción: con plantilla nula retorna null sin lanzar excepción")
    void render_nullTemplate_shouldReturnNull() {
        assertNull(renderer.render(null, Map.of("nombre", "Carlos")));
    }

    @Test
    @DisplayName("Caso excepción: con variables nulas retorna la plantilla sin modificar")
    void render_nullVariables_shouldReturnTemplateUntouched() {
        assertEquals("Hola {nombre}", renderer.render("Hola {nombre}", null));
    }
}