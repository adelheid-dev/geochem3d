package io.geochem3d.engine;

/**
 * Parâmetros da simulação estocástica. Mesma seed + mesmos parâmetros ⇒ mesma trajetória.
 *
 * @param seed                 semente do gerador pseudoaleatório
 * @param tickMillis           intervalo real entre ticks quando em execução contínua
 * @param shipSpeedKmPerTick   velocidade dos navios (1 tick = 1 dia; ~14 nós ≈ 620 km/dia)
 * @param relationVolatility   σ do passeio aleatório das relações bilaterais
 * @param relationReversion    θ — força de reversão à média das relações
 * @param stabilityVolatility  σ do passeio aleatório da estabilidade das nações
 * @param blockadeRate         probabilidade base, por tick, de surgir um bloqueio
 * @param priceVolatility      σ diário do log-preço dos metais
 * @param embargoOn            relação abaixo da qual um embargo é imposto
 * @param embargoOff           relação acima da qual o embargo é suspenso (histerese)
 */
public record SimConfig(
        long seed, long tickMillis, double shipSpeedKmPerTick,
        double relationVolatility, double relationReversion, double stabilityVolatility,
        double blockadeRate, double priceVolatility, double embargoOn, double embargoOff) {

    public static SimConfig defaults(long seed) {
        return new SimConfig(seed, 250, 620, 0.06, 0.02, 0.02, 0.04, 0.015, -0.55, -0.25);
    }

    public SimConfig withSeed(long newSeed) {
        return new SimConfig(newSeed, tickMillis, shipSpeedKmPerTick, relationVolatility, relationReversion,
            stabilityVolatility, blockadeRate, priceVolatility, embargoOn, embargoOff);
    }

    public SimConfig withTickMillis(long ms) {
        return new SimConfig(seed, ms, shipSpeedKmPerTick, relationVolatility, relationReversion,
            stabilityVolatility, blockadeRate, priceVolatility, embargoOn, embargoOff);
    }

    public SimConfig withBlockadeRate(double rate) {
        return new SimConfig(seed, tickMillis, shipSpeedKmPerTick, relationVolatility, relationReversion,
            stabilityVolatility, rate, priceVolatility, embargoOn, embargoOff);
    }
}
