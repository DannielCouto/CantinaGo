# Métricas técnicas (SCRUM-586, US11.4)

## Intenção

A gestora do serviço (MANAGER) e o administrador da plataforma (ADMIN) abrem no espaço Gestão um
painel com a saúde da plataforma: latência da API, taxa de erros e atraso da telemetria (Product
Specs 4.1: "o backoffice mostra latência, taxa de erros e atraso da telemetria"). Serve para ver,
durante o uso e nas demonstrações, se os SLOs da secção 4.2 estão a ser cumpridos.

**Objetivos:** um endpoint e um painel com as métricas técnicas desde o último arranque do backend.
**Não objetivos:** histórico entre arranques, janelas deslizantes, alertas, Prometheus/Grafana,
métricas de infraestrutura (CPU, memória, base de dados), métricas do frontend.
**Anti-objetivo:** números que parecem medidos mas misturam janelas (por exemplo, um p95 dos
últimos 2 minutos ao lado de um total desde o arranque), ou que contam os próprios pedidos do
painel.

## Abordagens

Janela de tempo (decisão do utilizador: opção A):

- **A (escolhida).** Desde o último arranque, em memória. Barato, sem tabelas; perde-se ao
  reiniciar, o que serve para acompanhar a saúde e para demonstrações.
- B. Janela deslizante recente (por exemplo 15 min), em memória: mais útil a ver ao vivo, mais
  código.
- C. Histórico guardado na base de dados: tendências entre dias, mas uma escrita por pedido, uma
  tabela nova e limpeza.

Como medir (decisão minha):

- **Contadores próprios com histograma de limites fixos (escolhido).** Um filtro regista cada
  pedido a `/api/**`; a telemetria regista o atraso de cada leitura. Os limites dos baldes incluem
  os alvos dos SLOs (300, 500, 800 ms e 5 s), por isso a percentagem dentro do SLO é exata e o p95
  é um limite superior ("≤ 250 ms"). Sem dependências novas, testável nos limites.
- Timers do Micrometer (`http.server.requests`, já ligado pelo Actuator): o p95 e o máximo decaem
  ao fim de ~2 min, o que mistura janelas (anti-objetivo).
- HdrHistogram: p95 exato, mas só vem como dependência de runtime do Micrometer; teria de ser
  declarado no pom. Um p95 por baldes chega para acompanhar SLOs.

## Medição

- **Histograma** (`LatencyHistogram`, no `backoffice`): limites em ms 1, 2, 5, 10, 25, 50, 100,
  150, 200, 250, 300, 400, 500, 600, 800, 1000, 1500, 2000, 3000, 5000, 10000 e um balde "mais".
  Guarda contagem, soma e máximo; thread-safe (`LongAdder`/`AtomicLong`). O p95 é o limite do
  primeiro balde onde a contagem acumulada chega a 95 % (p95 do balde "mais" = o máximo medido).
  `share(≤ limite)` dá a fração dentro de um alvo.
- **API** (`ApiMetricsFilter` + `ApiMetrics`, no `backoffice`): por método + rota da
  correspondência do Spring (`/api/stations/{id}/ebikes`, não o id concreto). Duração com
  `System.nanoTime()`. Conta: total, erros do servidor (5xx) e erros do cliente (4xx). Pedidos sem
  rota (404 do Spring) contam no total mas agrupados como "outros"; o mesmo para os 401/403 do
  Spring Security, que recusa antes de haver rota (decisão minha: chega para a saúde da
  plataforma). Fora: `/actuator/**` e o próprio `/api/kpis/technical`.
- **Taxa de erros** = 5xx / total (saúde da plataforma). Os 4xx aparecem à parte, como contagem,
  porque são quase sempre erros de quem chama (validação, 401/403, 409 de concorrência).
- **Atraso da telemetria** (`TelemetryLagRecorder`, no `telemetry`, implementa
  `TelemetryLagSource` do `backoffice`): no `TelemetryHandler`, para cada leitura válida com
  `timestamp`, atraso = `clock.instant()` − `timestamp`; negativo (relógios desacertados) conta como
  0. Leituras sem `timestamp` ou inválidas não contam. Guarda também a hora da última leitura.
  Alvo SLO2: < 5 s.
- **Desde quando:** a hora de arranque vem do `Clock` injetado quando o componente é criado.

## API

`GET /api/kpis/technical`, MANAGER ou ADMIN (403 aos outros, 401 sem token). Exemplo:

```json
{
  "since": "2026-12-05T09:00:00Z",
  "at": "2026-12-05T11:30:00Z",
  "api": {
    "requests": 1520, "serverErrors": 3, "errorRate": 0.00197, "clientErrors": 41,
    "p95Ms": 250, "meanMs": 38.2, "maxMs": 1210,
    "endpoints": [
      { "method": "POST", "path": "/api/orders", "requests": 120, "serverErrors": 0,
        "errorRate": 0.0, "p95Ms": 600, "meanMs": 180.4, "maxMs": 950,
        "sloMs": 800, "withinSlo": 0.983 }
    ]
  },
  "telemetry": {
    "readings": 5400, "p95Ms": 100, "meanMs": 21.0, "maxMs": 2300,
    "sloMs": 5000, "withinSlo": 1.0, "lastReadingAt": "2026-12-05T11:29:58Z"
  }
}
```

Taxas, médias e p95 são `null` sem pedidos ou leituras. `endpoints`: as rotas com SLO primeiro
(SLO1 `POST /api/reservations` 500 ms, SLO3 `POST /api/orders` 800 ms, SLO4
`GET /api/stations/{id}/ebikes` 300 ms), sempre presentes mesmo com 0 pedidos; depois as outras
por número de pedidos, no máximo 10. `sloMs`/`withinSlo` só nas rotas com SLO.

Módulos: o endpoint fica no `backoffice` (`TechnicalMetricsController`) e lê
`ApiMetrics` e `TelemetryLagSource`. O `telemetry` depende do `backoffice`, não o contrário,
como nos KPIs.

## Painel

`TechnicalMetricsPanel` no espaço Gestão, para MANAGER ou ADMIN, a seguir aos indicadores.
Atualiza sozinho a cada 10 s.

```
Métricas técnicas                       desde 05/12 09:00 (último arranque)
[Pedidos à API 1520] [Latência p95 ≤ 250 ms] [Taxa de erros 0,2 %] [Erros 4xx 41]
[Atraso da telemetria p95 ≤ 100 ms] [Leituras dentro do SLO 100 %] [Última leitura 11:29]

Rota                            Pedidos  p95        Média   Erros  SLO
POST /api/reservations          40       ≤ 400 ms   120 ms  0 %    ≤ 500 ms: 100 %
POST /api/orders                120      ≤ 600 ms   180 ms  0 %    ≤ 800 ms: 98 %
GET /api/stations/{id}/ebikes   300      ≤ 100 ms   15 ms   0 %    ≤ 300 ms: 100 %
GET /api/vendors                ...
```

Sem dados: "—". Erro ao carregar: alerta, como nos indicadores.

## Testes

- Unitários: `LatencyHistogram` nos limites (exatamente 300 ms fica dentro de "≤ 300"; 301 não;
  p95 com 19/20 e 20/20 pedidos; vazio), `ApiMetrics` (5xx vs 4xx, rota "outros", exclusões,
  ordem e corte a 10), atraso da telemetria (com e sem `timestamp`, negativo → 0), controlador
  (MANAGER e ADMIN 200, CUSTOMER 403, sem token 401, JSON).
- Integração: `TechnicalMetricsIT` com o contexto completo: chamar rotas reais e ver as contagens;
  entregar uma leitura ao `TelemetryHandler` e ver o atraso.
- Gherkin `metricas-tecnicas.feature` (`@SCRUM-586`): a gestora vê as métricas depois de pedidos
  à API; o administrador vê; outro papel é recusado; o atraso de uma leitura de telemetria aparece.
  As chaves Xray entram depois de chegar a `main`.
- Frontend: cartões, tabela, "—" sem dados, erro, atualização a cada 10 s.

## Fica para o construtor

Nomes das classes internas, formato exato dos números no painel, CSS (reutilizar o dos
indicadores).
