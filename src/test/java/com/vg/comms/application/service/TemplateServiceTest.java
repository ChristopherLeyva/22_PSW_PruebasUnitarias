package com.vg.comms.application.service;

import com.vg.comms.application.port.out.NotificationTemplateRepository;
import com.vg.comms.domain.exception.TemplateNotFoundException;
import com.vg.comms.domain.model.NotificationTemplate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("TemplateService (gestión de plantillas)")
class TemplateServiceTest {

    @Mock
    private NotificationTemplateRepository templateRepository;

    @Captor
    private ArgumentCaptor<NotificationTemplate> templateCaptor;

    private TemplateService templateService;
    private final UUID templateId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        templateService = new TemplateService(templateRepository);
    }

    @Test
    @DisplayName("Caso positivo: lista todas las plantillas")
    void listarTodas_shouldReturnAllTemplates() {
        when(templateRepository.findAll()).thenReturn(Flux.just(createTemplate(), createTemplate()));

        StepVerifier.create(templateService.listarTodas())
                .expectNextCount(2)
                .verifyComplete();
    }

    @Test
    @DisplayName("Caso positivo: lista solo las plantillas activas")
    void listarActivas_shouldReturnOnlyActive() {
        NotificationTemplate activa = createTemplate();
        activa.setIsActive(true);
        when(templateRepository.findAllActive()).thenReturn(Flux.just(activa));

        StepVerifier.create(templateService.listarActivas())
                .assertNext(t -> assertTrue(t.getIsActive()))
                .verifyComplete();
    }

    @Test
    @DisplayName("Caso positivo: obtiene plantilla por id existente")
    void obtenerPorId_shouldReturnExistingTemplate() {
        NotificationTemplate template = createTemplate();
        template.setId(templateId);
        when(templateRepository.findById(templateId)).thenReturn(Mono.just(template));

        StepVerifier.create(templateService.obtenerPorId(templateId))
                .assertNext(t -> assertEquals(templateId, t.getId()))
                .verifyComplete();
    }

    @Test
    @DisplayName("Caso excepción: plantilla inexistente por id lanza TemplateNotFoundException")
    void obtenerPorId_shouldFailWhenTemplateDoesNotExist() {
        when(templateRepository.findById(templateId)).thenReturn(Mono.empty());

        StepVerifier.create(templateService.obtenerPorId(templateId))
                .expectError(TemplateNotFoundException.class)
                .verify();
    }

    @Test
    @DisplayName("Caso positivo: crea plantilla con versión 1 y estado activo por defecto")
    void crear_shouldCreateTemplateWithDefaults() {
        when(templateRepository.save(any())).thenAnswer(inv -> Mono.just(inv.getArgument(0)));

        StepVerifier.create(templateService.crear("TPL_050", "EVENTO", "desc",
                        "web", "Asunto", "Cuerpo {alumno}", null))
                .assertNext(t -> {
                    assertEquals("TPL_050", t.getCode());
                    assertEquals("EVENTO", t.getEventName());
                    assertEquals(1, t.getVersion());
                    assertTrue(t.getIsActive());
                    assertNotNull(t.getCreatedAt());
                })
                .verifyComplete();

        verify(templateRepository).save(templateCaptor.capture());
        assertEquals(1, templateCaptor.getValue().getVersion());
    }

    @Test
    @DisplayName("Caso positivo: actualiza solo los campos no nulos")
    void actualizar_shouldUpdateOnlyNonNullFields() {
        NotificationTemplate existing = createTemplate();
        existing.setId(templateId);
        existing.setCode("TPL_001");
        existing.setEventName("BIENVENIDA");
        existing.setChannel("web");

        when(templateRepository.findById(templateId)).thenReturn(Mono.just(existing));
        when(templateRepository.save(any())).thenAnswer(inv -> Mono.just(inv.getArgument(0)));

        StepVerifier.create(templateService.actualizar(templateId, "TPL_002", null, null,
                        "ambos", null, null, null))
                .assertNext(t -> {
                    assertEquals("TPL_002", t.getCode());
                    assertEquals("BIENVENIDA", t.getEventName());
                    assertEquals("ambos", t.getChannel());
                })
                .verifyComplete();
    }

    @Test
    @DisplayName("Caso excepción: actualizar plantilla inexistente lanza excepción")
    void actualizar_shouldFailWhenTemplateDoesNotExist() {
        when(templateRepository.findById(templateId)).thenReturn(Mono.empty());

        StepVerifier.create(templateService.actualizar(templateId, "TPL_002", null, null,
                        null, null, null, false))
                .expectError(TemplateNotFoundException.class)
                .verify();
    }

    @Test
    @DisplayName("Caso positivo: elimina plantilla existente")
    void eliminar_shouldDeleteExistingTemplate() {
        NotificationTemplate existing = createTemplate();
        existing.setId(templateId);
        when(templateRepository.findById(templateId)).thenReturn(Mono.just(existing));
        when(templateRepository.deleteById(templateId)).thenReturn(Mono.empty());

        StepVerifier.create(templateService.eliminar(templateId))
                .verifyComplete();

        verify(templateRepository).deleteById(templateId);
    }

    @Test
    @DisplayName("Caso excepción: eliminar plantilla inexistente lanza excepción")
    void eliminar_shouldFailWhenTemplateDoesNotExist() {
        when(templateRepository.findById(templateId)).thenReturn(Mono.empty());

        StepVerifier.create(templateService.eliminar(templateId))
                .expectError(TemplateNotFoundException.class)
                .verify();

        verify(templateRepository, never()).deleteById(any());
    }

    @Test
    @DisplayName("Caso positivo: buscarPorCodigo devuelve la plantilla existente")
    void buscarPorCodigo_shouldReturnExistingTemplate() {
        NotificationTemplate template = createTemplate();
        template.setCode("TPL_001");
        when(templateRepository.findByCode("TPL_001")).thenReturn(Mono.just(template));

        StepVerifier.create(templateService.buscarPorCodigo("TPL_001"))
                .assertNext(t -> assertEquals("TPL_001", t.getCode()))
                .verifyComplete();
    }

    @Test
    @DisplayName("Caso excepción: buscarPorCodigo de plantilla inexistente lanza excepción")
    void buscarPorCodigo_shouldFailWhenTemplateDoesNotExist() {
        when(templateRepository.findByCode("TPL_999")).thenReturn(Mono.empty());

        StepVerifier.create(templateService.buscarPorCodigo("TPL_999"))
                .expectError(TemplateNotFoundException.class)
                .verify();
    }

    @Test
    @DisplayName("Caso positivo: buscarPorCategoria por código usa findByCode")
    void buscarPorCategoria_withCode_shouldUseFindByCode() {
        NotificationTemplate template = createTemplate();
        template.setCode("TPL_002");
        when(templateRepository.findByCode("TPL_002")).thenReturn(Mono.just(template));

        StepVerifier.create(templateService.buscarPorCategoria("TPL_002", null))
                .assertNext(t -> assertEquals("TPL_002", t.getCode()))
                .verifyComplete();
    }

    @Test
    @DisplayName("Caso positivo: buscarPorCategoria por evento usa findByEventName y descarta inactivas según repositorio")
    void buscarPorCategoria_withEventName_shouldUseFindByEventName() {
        NotificationTemplate t1 = createTemplate();
        t1.setIsActive(true);
        NotificationTemplate t2 = createTemplate();
        t2.setIsActive(false);
        when(templateRepository.findByEventName("FALTA")).thenReturn(Flux.just(t1, t2));

        StepVerifier.create(templateService.buscarPorCategoria(null, "FALTA"))
                .expectNextCount(2)
                .verifyComplete();
    }

    @Test
    @DisplayName("Caso positivo: sin código ni evento devuelve todas las plantillas")
    void buscarPorCategoria_withoutFilters_shouldReturnAll() {
        when(templateRepository.findAll()).thenReturn(Flux.just(createTemplate(), createTemplate()));

        StepVerifier.create(templateService.buscarPorCategoria(null, null))
                .expectNextCount(2)
                .verifyComplete();
    }

    private NotificationTemplate createTemplate() {
        NotificationTemplate t = new NotificationTemplate();
        t.setCode("TPL_001");
        t.setEventName("BIENVENIDA");
        t.setDescription("Bienvenida");
        t.setChannel("web");
        t.setSubject("Hola");
        t.setBodyTemplate("Hola {nombre}");
        t.setIsActive(false);
        t.setVersion(1);
        t.setCreatedAt(java.time.LocalDateTime.now());
        return t;
    }
}