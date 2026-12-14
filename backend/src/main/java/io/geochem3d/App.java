package io.geochem3d;

import io.geochem3d.api.ApiServer;
import io.geochem3d.engine.SimConfig;
import io.geochem3d.engine.SimulationEngine;
import io.geochem3d.engine.Snapshots.WorldState;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/**
 * Ponto de entrada.
 *
 * <pre>
 *   java -jar geochem3d.jar                         # servidor API em :7070 (serve ../frontend se existir)
 *   java -jar geochem3d.jar --console 365           # Fase 2: roda 365 ticks no console
 *   java -jar geochem3d.jar --seed 7 --port 8080 --tick-ms 100 --frontend ../frontend --autostart
 * </pre>
 */
public final class App {

    public static void main(String[] args) {
        long seed = 42;
        int port = 7070;
        long tickMs = 250;
        Integer consoleTicks = null;
        Path frontend = null;
        boolean autostart = false;

        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--seed"      -> seed = Long.parseLong(args[++i]);
                case "--port"      -> port = Integer.parseInt(args[++i]);
                case "--tick-ms"   -> tickMs = Long.parseLong(args[++i]);
                case "--frontend"  -> frontend = Path.of(args[++i]);
                case "--autostart" -> autostart = true;
                case "--console"   -> consoleTicks = (i + 1 < args.length && !args[i + 1].startsWith("--"))
                                                     ? Integer.parseInt(args[++i]) : 365;
                case "--version", "-v" -> { System.out.println("GeoChem3D " + version()); return; }
                case "--help", "-h" -> { printHelp(); return; }
                default -> { System.err.println("Argumento desconhecido: " + args[i]); printHelp(); System.exit(2); }
            }
        }

        SimConfig cfg = SimConfig.defaults(seed).withTickMillis(tickMs);
        SimulationEngine engine = new SimulationEngine(cfg);

        if (consoleTicks != null) {
            runConsole(engine, consoleTicks);
            return;
        }

        if (frontend == null) frontend = locateFrontend();
        ApiServer server = new ApiServer(engine);
        try {
            server.start(port, frontend);
        } catch (RuntimeException e) {
            if (isPortInUse(e)) {
                System.err.printf("""
                    %nERRO: a porta %d já está em uso.
                      • No Eclipse, pare a execução anterior (quadrado vermelho no Console), ou
                      • rode com outra porta: --port 8080
                    %n""", port);
                engine.shutdown();
                System.exit(1);
            }
            throw e;
        }
        if (autostart) engine.start();

        System.out.printf("GeoChem3D %s - API em http://localhost:%d/api/health (seed=%d)%n", version(), port, seed);
        if (frontend != null) System.out.printf("Frontend servido em http://localhost:%d/ (de %s)%n", port, frontend.toAbsolutePath().normalize());

        Runtime.getRuntime().addShutdownHook(new Thread(() -> { server.stop(); engine.shutdown(); }));
    }

    /** Versão gravada no manifesto do jar (Implementation-Version); "dev" ao rodar pela IDE. */
    static String version() {
        String v = App.class.getPackage().getImplementationVersion();
        return v != null ? v : "dev";
    }

    private static boolean isPortInUse(Throwable e) {
        for (Throwable t = e; t != null; t = t.getCause())
            if (t instanceof java.net.BindException) return true;
        return false;
    }

    /** Procura a pasta frontend relativa ao diretório de execução (raiz do repo ou backend/). */
    private static Path locateFrontend() {
        for (String candidate : new String[] { "frontend", "../frontend" }) {
            Path p = Path.of(candidate);
            if (Files.isRegularFile(p.resolve("index.html"))) return p;
        }
        return null;
    }

    private static void runConsole(SimulationEngine engine, int ticks) {
        Locale.setDefault(Locale.US);
        System.out.println("=== GeoChem3D — modo console ===");
        System.out.println("seed=" + engine.config().seed() + "  ticks=" + ticks);
        int every = Math.max(1, ticks / 12);
        long t0 = System.nanoTime();
        long lastEventTick = 0;
        for (int i = 1; i <= ticks; i++) {
            engine.step();
            if (i % every == 0 || i == ticks) {
                WorldState s = engine.snapshot();
                var st = s.stats();
                System.out.printf("dia %4d | navios %3d (retidos %2d) | embargos %2d | bloqueios %d | entregas %4d | ",
                    s.tick(), st.shipsAtSea() + st.shipsHeld(), st.shipsHeld(), st.activeEmbargoes(),
                    st.activeBlockades(), st.shipsDelivered());
                s.markets().forEach(m -> System.out.printf("%s $%.0f  ", m.metal(), m.price()));
                System.out.println();
                for (var ev : engine.eventsSince(lastEventTick)) {
                    if (ev.type() != io.geochem3d.engine.SimEvent.Type.SHIP_HELD)
                        System.out.printf("        [%4d] %-16s %s%n", ev.tick(), ev.type(), ev.message());
                }
                lastEventTick = s.tick();
            }
        }
        WorldState s = engine.snapshot();
        double secs = (System.nanoTime() - t0) / 1e9;
        System.out.println("--- Resumo ---");
        s.stats().metalProducedKt().forEach((k, v) -> System.out.printf("  %-3s produzido: %,12.1f kt%n", k, v));
        System.out.printf("  Energia total: %,.0f MWh | CO2: %,.1f kt%n", s.stats().totalEnergyMWh(), s.stats().totalCo2Kt());
        System.out.printf("  %d ticks em %.3f s (%.0f ticks/s)%n", ticks, secs, ticks / secs);
    }

    private static void printHelp() {
        System.out.println("""
            Uso: java -jar geochem3d.jar [opções]
              --console [N]     roda N ticks no console (padrão 365) e sai
              --version         mostra a versão e sai
              --seed S          semente da simulação (padrão 42)
              --port P          porta HTTP (padrão 7070)
              --tick-ms MS      intervalo entre ticks em execução contínua (padrão 250)
              --frontend DIR    pasta do frontend a servir (padrão: ./frontend ou ../frontend)
              --autostart       inicia o loop da simulação ao subir o servidor
            """);
    }
}
