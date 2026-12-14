package io.geochem3d.api;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.geochem3d.chemistry.ProcessCatalog;
import io.geochem3d.chemistry.RefiningProcess;
import io.geochem3d.engine.SimulationEngine;
import io.geochem3d.engine.Snapshots.WorldState;
import io.javalin.Javalin;
import io.javalin.http.Context;
import io.javalin.http.HttpStatus;
import io.javalin.http.staticfiles.Location;
import io.javalin.json.JavalinJackson;
import io.javalin.websocket.WsContext;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * Camada de exposição: REST/JSON + WebSocket sobre o {@link SimulationEngine}.
 *
 * <pre>
 *  GET    /api/health                      status do servidor
 *  GET    /api/world                       topologia estática (nações, instalações, arcos das rotas)
 *  GET    /api/state                       estado dinâmico do tick atual
 *  GET    /api/events?since=TICK           eventos posteriores a TICK
 *  POST   /api/sim/start | /pause          controla o loop contínuo
 *  POST   /api/sim/step?n=1                avança N ticks manualmente
 *  POST   /api/sim/reset   {"seed":42}     reinicia (seed opcional)
 *  POST   /api/sim/speed?ms=250            intervalo entre ticks
 *  POST   /api/blockades   {...}           cria zona de bloqueio
 *  DELETE /api/blockades/{id}              remove zona de bloqueio
 *  PUT    /api/relations/{a}/{b} {...}     ajusta relação/tarifa/embargo
 *  GET    /api/trade/path?from=A&amp;to=B      melhor rota comercial (Dijkstra)
 *  GET    /api/chemistry/processes         catálogo de processos de refino
 *  POST   /api/chemistry/refine {...}      calcula um lote de refino
 *  WS     /ws/state                        stream {"type":"state","data":...} a cada tick
 * </pre>
 */
public final class ApiServer {

    private final SimulationEngine engine;
    private final ObjectMapper mapper = new ObjectMapper();
    private final Set<WsContext> sessions = ConcurrentHashMap.newKeySet();
    private final Consumer<WorldState> broadcaster = this::broadcast;
    private Javalin app;

    public ApiServer(SimulationEngine engine) {
        this.engine = engine;
    }

    public Javalin start(int port, Path staticDir) {
        app = Javalin.create(cfg -> {
            cfg.showJavalinBanner = false;
            cfg.jsonMapper(new JavalinJackson(mapper, false));
            cfg.bundledPlugins.enableCors(cors -> cors.addRule(rule -> rule.anyHost()));
            if (staticDir != null && Files.isDirectory(staticDir)) {
                cfg.staticFiles.add(sf -> {
                    sf.hostedPath = "/";
                    sf.directory = staticDir.toAbsolutePath().toString();
                    sf.location = Location.EXTERNAL;
                });
            }
        });

        registerRoutes(app);
        engine.addListener(broadcaster);
        app.start(port);
        return app;
    }

    public void stop() {
        engine.removeListener(broadcaster);
        if (app != null) app.stop();
    }

    public int port() { return app.port(); }

    // ------------------------------------------------------------------

    private void registerRoutes(Javalin app) {
        app.exception(IllegalArgumentException.class, (e, ctx) ->
            ctx.status(HttpStatus.BAD_REQUEST).json(Map.of("error", e.getMessage())));
        app.exception(JsonProcessingException.class, (e, ctx) ->
            ctx.status(HttpStatus.BAD_REQUEST).json(Map.of("error", "JSON inválido: " + e.getOriginalMessage())));

        app.get("/api/health", ctx -> ctx.json(Map.of(
            "status", "ok", "tick", engine.tick(), "running", engine.isRunning(), "clients", sessions.size())));

        app.get("/api/world", ctx -> ctx.json(engine.topology()));
        app.get("/api/state", ctx -> ctx.json(engine.snapshot()));
        app.get("/api/config", ctx -> ctx.json(engine.config()));
        app.get("/api/events", ctx -> {
            long since = Long.parseLong(Objects.requireNonNullElse(ctx.queryParam("since"), "-1"));
            ctx.json(engine.eventsSince(since));
        });

        app.post("/api/sim/start", ctx -> { engine.start(); ctx.json(Map.of("running", true)); });
        app.post("/api/sim/pause", ctx -> { engine.pause(); ctx.json(Map.of("running", false)); });
        app.post("/api/sim/step", ctx -> {
            int n = Integer.parseInt(Objects.requireNonNullElse(ctx.queryParam("n"), "1"));
            if (n < 1 || n > 10_000) throw new IllegalArgumentException("n deve estar em [1, 10000]");
            ctx.json(engine.stepN(n));
        });
        app.post("/api/sim/speed", ctx -> {
            long ms = Long.parseLong(Objects.requireNonNullElse(ctx.queryParam("ms"), "250"));
            engine.setTickMillis(ms);
            ctx.json(Map.of("tickMillis", engine.config().tickMillis()));
        });
        app.post("/api/sim/reset", ctx -> {
            JsonNode body = bodyOrEmpty(ctx);
            boolean wasRunning = engine.isRunning();
            engine.pause();
            long seed = body.has("seed") ? body.get("seed").asLong() : engine.config().seed();
            engine.reset(engine.config().withSeed(seed));
            if (wasRunning) engine.start();
            broadcast(engine.snapshot());
            ctx.json(Map.of("seed", seed, "tick", engine.tick()));
        });

        app.post("/api/blockades", ctx -> {
            JsonNode b = bodyOrEmpty(ctx);
            requireFields(b, "lat", "lon", "radiusKm");
            var dto = engine.addBlockade(b.path("name").asText(null), b.get("lat").asDouble(),
                b.get("lon").asDouble(), b.get("radiusKm").asDouble(), b.path("ttl").asInt(-1));
            broadcast(engine.snapshot());
            ctx.status(HttpStatus.CREATED).json(dto);
        });
        app.delete("/api/blockades/{id}", ctx -> {
            if (!engine.removeBlockade(ctx.pathParam("id"))) {
                ctx.status(HttpStatus.NOT_FOUND).json(Map.of("error", "Bloqueio não encontrado"));
                return;
            }
            broadcast(engine.snapshot());
            ctx.status(HttpStatus.NO_CONTENT);
        });

        app.put("/api/relations/{a}/{b}", ctx -> {
            JsonNode b = bodyOrEmpty(ctx);
            engine.setRelation(ctx.pathParam("a").toUpperCase(), ctx.pathParam("b").toUpperCase(),
                b.has("relation") ? b.get("relation").asDouble() : null,
                b.has("tariff") ? b.get("tariff").asDouble() : null,
                b.has("embargo") ? b.get("embargo").asBoolean() : null,
                b.path("pinned").asBoolean(true));
            broadcast(engine.snapshot());
            ctx.json(Map.of("ok", true));
        });

        app.get("/api/trade/path", ctx -> {
            String from = ctx.queryParam("from"), to = ctx.queryParam("to");
            if (from == null || to == null) throw new IllegalArgumentException("Informe from e to");
            ctx.json(Map.of("path", engine.tradePath(from.toUpperCase(), to.toUpperCase())));
        });

        app.get("/api/chemistry/processes", ctx -> ctx.json(ProcessCatalog.all().stream().map(ApiServer::processDto).toList()));
        app.post("/api/chemistry/refine", ctx -> {
            JsonNode b = bodyOrEmpty(ctx);
            requireFields(b, "processId", "oreTonnes", "oreGrade", "targetPurity");
            RefiningProcess p = ProcessCatalog.get(b.get("processId").asText());
            ctx.json(p.refine(b.get("oreTonnes").asDouble(), b.get("oreGrade").asDouble(),
                b.get("targetPurity").asDouble()));
        });

        app.ws("/ws/state", ws -> {
            ws.onConnect(ctx -> {
                sessions.add(ctx);
                ctx.send(envelope("topology", engine.topology()));
                ctx.send(envelope("state", engine.snapshot()));
            });
            ws.onClose(ctx -> sessions.remove(ctx));
            ws.onError(ctx -> sessions.remove(ctx));
            // Comandos simples pelo próprio socket: {"cmd":"start"|"pause"|"step"}
            ws.onMessage(ctx -> {
                JsonNode msg = mapper.readTree(ctx.message());
                switch (msg.path("cmd").asText()) {
                    case "start" -> engine.start();
                    case "pause" -> engine.pause();
                    case "step"  -> engine.stepN(Math.max(1, msg.path("n").asInt(1)));
                    default -> ctx.send(envelope("error", Map.of("error", "Comando desconhecido")));
                }
            });
        });
    }

    private void broadcast(WorldState s) {
        if (sessions.isEmpty()) return;
        String json = envelope("state", s);
        for (WsContext ctx : sessions) {
            try {
                ctx.send(json);
            } catch (Exception e) { // sessão fechada/quebrada: descarta
                sessions.remove(ctx);
            }
        }
    }

    private String envelope(String type, Object data) {
        try {
            return mapper.writeValueAsString(Map.of("type", type, "data", data));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    private JsonNode bodyOrEmpty(Context ctx) throws JsonProcessingException {
        String body = ctx.body();
        return body.isBlank() ? mapper.createObjectNode() : mapper.readTree(body);
    }

    private static void requireFields(JsonNode b, String... fields) {
        for (String f : fields)
            if (!b.hasNonNull(f)) throw new IllegalArgumentException("Campo obrigatório ausente: " + f);
    }

    private static Map<String, Object> processDto(RefiningProcess p) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", p.id());
        m.put("name", p.name());
        m.put("metal", p.metal());
        m.put("feedMineral", p.feedMineral());
        m.put("reaction", p.reaction().toString());
        m.put("operatingTempK", p.operatingTempK());
        m.put("deltaH_kJ", p.reaction().deltaH_kJ());
        m.put("deltaS_JK", p.reaction().deltaS_JK());
        m.put("gibbs_kJ", p.gibbs_kJ());
        m.put("crossoverTempK", p.reaction().crossoverTemperatureK());
        m.put("spontaneous", p.thermodynamicallySpontaneous());
        m.put("electrolytic", p.electrolytic());
        m.put("stoichiometricFactor", p.stoichiometricFactor());
        m.put("basePurity", p.basePurity());
        return m;
    }
}
