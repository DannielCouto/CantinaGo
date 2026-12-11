# Resultados dos testes de carga k6 (SCRUM-1134)

Execução de 2026-12-11, com a stack completa (`docker compose`) num portátil de desenvolvimento
(WSL2, 16 CPUs lógicos, 16 GB de RAM), k6 v2.3.0 a correr num contentor na mesma rede Docker.
**Não é um ambiente de produção:** cliente e servidor partilham a máquina e não há latência de
rede real, por isso estes números mostram que a aplicação cumpre os SLOs com folga, não o
desempenho de um deploy. Quando houver ambiente de deploy, repetir os testes contra ele
(`BASE_URL`, ver [README](README.md)).

Cada teste: 15 s a subir a carga, 1 min com a carga máxima, 5 s a descer. Os resumos completos
estão em [`results/`](results/).

| SLO | Alvo | Carga | Resultado | Pedidos | Verificações | Estado |
|---|---|---|---|---|---|---|
| SLO1 | p95 `POST /api/reservations` < 500 ms | 50 VUs | p95 = 4,3 ms (máx. 35,8 ms) | 10 529 (3 500 iterações) | 100 % | PASS |
| SLO2 | Atraso leitura → estado < 5 s | 10 leituras/s | p95 = 50 ms (máx. 112 ms), ritmo medido 9,7 leituras/s | 14 (leituras dos KPIs) | 100 % | PASS |
| SLO3 | p95 `POST /api/orders` < 800 ms, erros < 1 % | 100 VUs | p95 = 4,6 ms (máx. 11,9 ms), 0 % de erros em 1 189 pedidos | 2 485 (1 089 iterações) | 100 % | PASS |
| SLO4 | p95 `GET /api/stations/{id}/ebikes` < 300 ms | 50 VUs | p95 = 3,5 ms (máx. 20,9 ms) | 3 532 | 100 % | PASS |

## Notas

- **SLO2:** o atraso é medido pelo backend (US11.4) e lido de `GET /api/kpis/technical`. O ritmo
  de 9,7 leituras/s (alvo ≥ 9,5) confirma que o simulador estava mesmo a 10 leituras/s
  (30 e-bikes, `TICK_SECONDS=3`).
- **SLO3:** 1 189 encomendas para 1 089 iterações completas: as restantes ficaram a meio quando a
  carga desceu. Os cancelamentos não contam para o p95 nem para a taxa de erros do SLO.

## Verificação negativa

Para confirmar que os *thresholds* falham quando o SLO não é cumprido, correram-se duas variantes
que terminaram com o código 99 (FAIL), como esperado:

- SLO2 com o simulador a 6 leituras/s (`TICK_SECONDS=5`): falha o ritmo mínimo.
- SLO4 com o backend limitado a `--cpus 0.05`: o p95 passa os 300 ms.
