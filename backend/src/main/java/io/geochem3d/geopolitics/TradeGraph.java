package io.geochem3d.geopolitics;

import java.util.*;

/**
 * Grafo geopolítico dirigido de relações comerciais (nações = vértices, relações = arestas).
 */
public final class TradeGraph {

    private final Map<String, Nation> nations = new LinkedHashMap<>();
    private final Map<String, Map<String, TradeRelation>> adj = new LinkedHashMap<>();

    public void addNation(Nation n) {
        nations.put(n.code(), n);
        adj.computeIfAbsent(n.code(), k -> new LinkedHashMap<>());
    }

    /** Cria arestas nos dois sentidos com os mesmos parâmetros iniciais. */
    public void connect(String a, String b, double relation, double tariff) {
        require(a); require(b);
        adj.get(a).put(b, new TradeRelation(a, b, relation, tariff));
        adj.get(b).put(a, new TradeRelation(b, a, relation, tariff));
    }

    /** Conecta todos os pares ainda não conectados com relação neutra. */
    public void connectAllRemaining(double relation, double tariff) {
        for (String a : nations.keySet())
            for (String b : nations.keySet())
                if (!a.equals(b) && !adj.get(a).containsKey(b))
                    adj.get(a).put(b, new TradeRelation(a, b, relation, tariff));
    }

    private void require(String code) {
        if (!nations.containsKey(code)) throw new IllegalArgumentException("Nação desconhecida: " + code);
    }

    public Nation nation(String code)                { require(code); return nations.get(code); }
    public Collection<Nation> nations()              { return nations.values(); }
    public Optional<TradeRelation> edge(String a, String b) {
        return Optional.ofNullable(adj.getOrDefault(a, Map.of()).get(b));
    }

    public List<TradeRelation> edges() {
        List<TradeRelation> all = new ArrayList<>();
        adj.values().forEach(m -> all.addAll(m.values()));
        return all;
    }

    /** Comércio exportador→importador é permitido se nenhum dos lados impõe embargo. */
    public boolean canTrade(String exporter, String importer) {
        if (exporter.equals(importer)) return true;
        boolean imp = edge(importer, exporter).map(TradeRelation::embargo).orElse(false);
        boolean exp = edge(exporter, importer).map(TradeRelation::embargo).orElse(false);
        return !imp && !exp;
    }

    /** Tarifa cobrada pelo importador sobre bens do exportador. */
    public double tariff(String exporter, String importer) {
        if (exporter.equals(importer)) return 0;
        return edge(importer, exporter).map(TradeRelation::tariff).orElse(0.0);
    }

    /**
     * Dijkstra sobre o custo das arestas — melhor rota comercial (possivelmente com
     * triangulação via terceiros países quando há embargo direto).
     *
     * @return lista de códigos de {@code from} até {@code to}, vazia se inalcançável
     */
    public List<String> cheapestTradePath(String from, String to) {
        require(from); require(to);
        Map<String, Double> dist = new HashMap<>();
        Map<String, String> prev = new HashMap<>();
        PriorityQueue<Map.Entry<String, Double>> pq = new PriorityQueue<>(Map.Entry.comparingByValue());
        dist.put(from, 0.0);
        pq.add(Map.entry(from, 0.0));
        while (!pq.isEmpty()) {
            var cur = pq.poll();
            String u = cur.getKey();
            if (cur.getValue() > dist.getOrDefault(u, Double.POSITIVE_INFINITY)) continue;
            if (u.equals(to)) break;
            for (TradeRelation e : adj.get(u).values()) {
                // aresta u→v transitável se v aceita importar de u
                TradeRelation back = adj.get(e.to()).get(u);
                double c = Math.max(e.cost(), back == null ? 1.0 : back.cost());
                if (Double.isInfinite(c)) continue;
                double nd = cur.getValue() + c;
                if (nd < dist.getOrDefault(e.to(), Double.POSITIVE_INFINITY)) {
                    dist.put(e.to(), nd);
                    prev.put(e.to(), u);
                    pq.add(Map.entry(e.to(), nd));
                }
            }
        }
        if (!dist.containsKey(to)) return List.of();
        LinkedList<String> path = new LinkedList<>();
        for (String at = to; at != null; at = prev.get(at)) path.addFirst(at);
        return path;
    }

    public void reset() {
        nations.values().forEach(Nation::reset);
        edges().forEach(TradeRelation::reset);
    }
}
