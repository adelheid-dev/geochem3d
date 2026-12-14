package io.geochem3d.engine;

/** Evento discreto da simulação (exposto em /api/events e no stream WebSocket). */
public record SimEvent(long tick, Type type, String message) {
    public enum Type { EMBARGO, EMBARGO_LIFTED, BLOCKADE, BLOCKADE_CLEARED, SHIP_HELD, PRICE_SHOCK, INFO }
}
