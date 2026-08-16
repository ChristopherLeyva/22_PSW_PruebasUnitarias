package com.vg.comms.domain.service;

import com.vg.comms.application.port.out.EnrollmentClient;
import com.vg.comms.application.port.out.UserServiceClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("TemplateVariableResolver (dominio)")
class TemplateVariableResolverTest {

    @Mock
    private UserServiceClient userClient;
    @Mock
    private EnrollmentClient enrollmentClient;

    private TemplateVariableResolver resolver;
    private final UUID destinatarioId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        resolver = new TemplateVariableResolver(userClient, enrollmentClient);
    }

    @Test
    @DisplayName("Caso positivo: devuelve las variables provistas cuando no hay variables resolubles")
    void resolve_shouldReturnProvidedVariablesWhenNothingResolvable() {
        Map<String, String> provided = new HashMap<>(Map.of("mensaje", "Texto libre"));

        StepVerifier.create(resolver.resolve(destinatarioId, "Aviso importante", provided))
                .assertNext(result -> assertEquals("Texto libre", result.get("mensaje")))
                .verifyComplete();

        verify(userClient, never()).obtenerUsuario(any());
        verify(enrollmentClient, never()).obtenerMatriculaEstudiante(any());
    }

    @Test
    @DisplayName("Caso positivo: resuelve variables locales institucion, fecha y hora")
    void resolve_shouldAddLocalVariables() {
        StepVerifier.create(resolver.resolve(destinatarioId,
                        "Bienvenido a {institucion} el {fecha} a las {hora}", Map.of()))
                .assertNext(result -> {
                    assertEquals("Edunova", result.get("institucion"));
                    assertEquals(java.time.LocalDate.now()
                            .format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy")), result.get("fecha"));
                    assertEquals(java.time.LocalTime.now()
                            .format(java.time.format.DateTimeFormatter.ofPattern("HH:mm")), result.get("hora"));
                })
                .verifyComplete();

        verify(userClient, never()).obtenerUsuario(any());
    }

    @Test
    @DisplayName("Caso positivo: resuelve variables del usuario desde user-service")
    void resolve_shouldResolveUserVariables() {
        when(userClient.obtenerUsuario(destinatarioId)).thenReturn(Mono.just(
                Map.of("firstName", "Carlos", "lastName", "Leyva", "email", "carlos@vg.com")));

        StepVerifier.create(resolver.resolve(destinatarioId, "Hola {nombre} {apellido}, tu email {email}", Map.of()))
                .assertNext(result -> {
                    assertEquals("Carlos", result.get("nombre"));
                    assertEquals("Leyva", result.get("apellido"));
                    assertEquals("carlos@vg.com", result.get("email"));
                })
                .verifyComplete();
    }

    @Test
    @DisplayName("Caso positivo: resuelve variables de matrícula desde enrollment-service")
    void resolve_shouldResolveEnrollmentVariables() {
        when(enrollmentClient.obtenerMatriculaEstudiante(destinatarioId)).thenReturn(Mono.just(
                Map.of("gradeName", "Tercero", "sectionName", "B", "grade", "3")));

        StepVerifier.create(resolver.resolve(destinatarioId, "Curso {curso}, grado {grado}, sección {seccion}", Map.of()))
                .assertNext(result -> {
                    assertEquals("Tercero", result.get("curso"));
                    assertEquals("Tercero", result.get("grado"));
                    assertEquals("B", result.get("seccion"));
                })
                .verifyComplete();
    }

    @Test
    @DisplayName("Caso negativo: la variable provista por el cliente tiene prioridad sobre la del servicio")
    void resolve_shouldPreferUserProvidedVariable() {
        Map<String, String> provided = Map.of("nombre", "Ana");

        StepVerifier.create(resolver.resolve(destinatarioId, "Hola {nombre}", provided))
                .assertNext(result -> assertEquals("Ana", result.get("nombre")))
                .verifyComplete();

        verify(userClient, never()).obtenerUsuario(destinatarioId);
    }

    @Test
    @DisplayName("Caso negocio tolerante: si user-service falla, no rompe la resolución")
    void resolve_shouldNotFailWhenUserServiceErrors() {
        when(userClient.obtenerUsuario(destinatarioId)).thenReturn(Mono.error(new RuntimeException("timeout")));

        StepVerifier.create(resolver.resolve(destinatarioId, "Hola {nombre}!", Map.of()))
                .assertNext(result -> assertEquals(0, result.size()))
                .verifyComplete();
    }
}