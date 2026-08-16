package com.vg.comms.application.port.in;

import com.vg.comms.application.port.in.dto.HistoryResponse;
import com.vg.comms.application.port.in.dto.PagedResponse;
import com.vg.comms.application.port.in.dto.SendGroupedRequest;
import com.vg.comms.application.port.in.dto.SendRequest;
import com.vg.comms.application.port.in.dto.SendResponse;
import reactor.core.publisher.Mono;

import java.util.UUID;

public interface SendUseCase {

    Mono<SendResponse> send(SendRequest request);
    Mono<SendResponse> sendGrouped(SendGroupedRequest request);
    Mono<PagedResponse<HistoryResponse>> getHistory(UUID destinatarioId, int page, int size);
}
