package com.vg.comms.application.port.out;

import reactor.core.publisher.Mono;

import java.util.List;
import java.util.Map;
import java.util.UUID;

public interface EnrollmentClient {
    Mono<List<UUID>> obtenerAlumnosPorGrado(Integer gradeId, Integer yearId);
    Mono<List<UUID>> obtenerAlumnosPorSeccion(Integer gradeId, Integer sectionId, Integer yearId);
    Mono<Map<String, Object>> obtenerMatriculaEstudiante(UUID studentId);
}
