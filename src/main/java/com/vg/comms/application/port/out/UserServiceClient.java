package com.vg.comms.application.port.out;

import reactor.core.publisher.Mono;

import java.util.List;
import java.util.Map;
import java.util.UUID;

public interface UserServiceClient {
    Mono<Boolean> validarUsuario(UUID userId);
    Mono<List<UUID>> obtenerPadresDeAlumno(UUID studentId);
    Mono<List<UUID>> obtenerTodosLosPadres();
    Mono<Map<String, Object>> obtenerUsuario(UUID userId);
    Mono<List<UUID>> obtenerHijosDePadre(UUID parentId);
}
