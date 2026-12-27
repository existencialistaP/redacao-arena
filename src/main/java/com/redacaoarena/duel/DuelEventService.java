package com.redacaoarena.duel;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

@Service
public class DuelEventService {

    private final SimpMessagingTemplate messaging;

    public DuelEventService(SimpMessagingTemplate messaging) {
        this.messaging = messaging;
    }

    public void publicar(UUID partidaId, String tipo, Map<String, Object> payload) {
        Map<String, Object> evento = new LinkedHashMap<>();
        evento.put("tipo", tipo);
        evento.put("partidaId", partidaId);
        if (payload != null) {
            payload.forEach((chave, valor) -> {
                if (valor != null) {
                    evento.put(chave, valor);
                }
            });
        }
        messaging.convertAndSend("/topic/duels/" + partidaId + "/events", evento);
    }
}
