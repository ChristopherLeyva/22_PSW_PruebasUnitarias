package com.vg.comms.application.port.in;

import com.vg.comms.domain.model.BroadcastMessage;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.Map;
import java.util.UUID;

public interface BroadcastUseCase {
    Mono<BroadcastMessage> enviarComunicado(List<UUID> destinatariosIds, String plantillaId,
                                             String prioridad, UUID senderUserId, String segmentType,
                                             Map<String, String> variables);
    Mono<List<UUID>> obtenerDestinatarios(String segmentType, Integer gradeId, Integer sectionId);
}
