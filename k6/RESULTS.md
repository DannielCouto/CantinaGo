# Resultados dos testes de carga k6 (SCRUM-1134)

Os 4 SLOs passam no ambiente de deploy e numa stack local. Cada teste: 15 s a subir a carga, 1 min
com a carga máxima, 5 s a descer (o SLO2 não tem subida: observa o simulador durante 1 min).

## Ambiente de deploy, no próprio servidor (2026-12-14)

Execução do workflow [*Load tests*](https://github.com/DannielCouto/CantinaGo/actions/runs/49415159659)
com a versão `48f9c30` do `dev`, entre as 23:02 e as 23:08 UTC. O k6 v2.3.0 correu num contentor na
própria VM, por isso os tempos **não incluem a rede** até ao utilizador. É a referência para as
execuções seguintes do workflow e para o SLO2 e o SLO4 que correm depois de cada deploy. Resumos completos em
[`results/deploy-server/`](results/deploy-server/).

| SLO | Alvo | Carga | Resultado | Pedidos | Verificações | Estado |
|---|---|---|---|---|---|---|
| SLO1 | p95 `POST /api/reservations` < 500 ms | 50 VUs | p95 = 20,2 ms (máx. 115,3 ms) | 10 263 (3 448 iterações) | 100 % | PASS |
| SLO2 | Atraso leitura → estado < 5 s | 10 leituras/s | p95 = 100 ms, ritmo medido 10,0 leituras/s | 14 (leituras dos KPIs) | 100 % | PASS |
| SLO3 | p95 `POST /api/orders` < 800 ms, erros < 1 % | 100 VUs | p95 = 17,6 ms (máx. 135,8 ms), 0 % de erros em 3 515 pedidos | 7 149 (3 515 iterações) | 100 % | PASS |
| SLO4 | p95 `GET /api/stations/{id}/ebikes` < 300 ms | 50 VUs | p95 = 9,1 ms (máx. 39,6 ms) | 3 513 | 100 % | PASS |

- **E-bikes:** havia 20 reserváveis no início do SLO4 e 21 no início do SLO1. No SLO1, 3 336 das
  3 421 reservas foram aceites e 85 receberam 409 (a e-bike foi reservada por outro estafeta).
- **Limpeza:** no fim, o workflow apagou 300 contas de teste, 7 012 encomendas e 6 560 reservas,
  incluindo as da execução por VPN descrita abaixo.

## Ambiente de deploy, por VPN (2026-12-14)

Execução contra `http://deti-tqs-23.ua.pt:8000` (VM do departamento), com a versão `24af4ff` do
`dev`, entre as 16:11 e as 16:18 UTC. O k6 v2.3.0 correu num PC ligado à rede da UA por VPN,
por isso os tempos dos pedidos **incluem a rede** (o pedido mais rápido ao SLO4 demorou 12 ms).
Resumos completos em [`results/deploy/`](results/deploy/).

| SLO | Alvo | Carga | Resultado | Pedidos | Verificações | Estado |
|---|---|---|---|---|---|---|
| SLO1 | p95 `POST /api/reservations` < 500 ms | 50 VUs | p95 = 30,5 ms (máx. 258,2 ms) | 9 940 (3 329 iterações) | 100 % | PASS |
| SLO2 | Atraso leitura → estado < 5 s | 10 leituras/s | p95 = 200 ms, ritmo medido 10,0 leituras/s | 14 (leituras dos KPIs) | 100 % | PASS |
| SLO3 | p95 `POST /api/orders` < 800 ms, erros < 1 % | 100 VUs | p95 = 26,3 ms (máx. 153,2 ms), 0 % de erros em 3 495 pedidos | 7 110 (3 495 iterações) | 100 % | PASS |
| SLO4 | p95 `GET /api/stations/{id}/ebikes` < 300 ms | 50 VUs | p95 = 24,1 ms (máx. 53,1 ms) | 3 469 | 100 % | PASS |

- **E-bikes:** havia 23 reserváveis no início do SLO4 e 24 no início do SLO1. No SLO1, 3 224 das
  3 329 reservas foram aceites e 105 receberam 409 (a e-bike foi reservada por outro estafeta).
- **Execução anulada:** uma primeira execução do SLO4, a 2026-12-13, não conta: todas as
  respostas eram listas vazias. No dia seguinte as 30 e-bikes do deploy estavam em manutenção, por
  avarias simuladas cujos tickets ninguém fechava. Desde então o SLO1 e o SLO4 falham se não houver
  e-bikes reserváveis, e o simulador do deploy não gera avarias.

## Stack local (2026-12-11)

Stack completa (`docker compose`) num portátil de desenvolvimento
(WSL2, 16 CPUs lógicos, 16 GB de RAM), k6 v2.3.0 a correr num contentor na mesma rede Docker.
Cliente e servidor partilham a máquina e não há latência de rede real, por isso estes números mostram
que a aplicação cumpre os SLOs com folga, não o desempenho de um deploy. Os resumos completos estão em
[`results/`](results/).

| SLO | Alvo | Carga | Resultado | Pedidos | Verificações | Estado |
|---|---|---|---|---|---|---|
| SLO1 | p95 `POST /api/reservations` < 500 ms | 50 VUs | p95 = 4,3 ms (máx. 35,8 ms) | 10 529 (3 500 iterações) | 100 % | PASS |
| SLO2 | Atraso leitura → estado < 5 s | 10 leituras/s | p95 = 50 ms (máx. 112 ms), ritmo medido 9,7 leituras/s | 14 (leituras dos KPIs) | 100 % | PASS |
| SLO3 | p95 `POST /api/orders` < 800 ms, erros < 1 % | 100 VUs | p95 = 4,6 ms (máx. 11,9 ms), 0 % de erros em 1 189 pedidos | 2 485 (1 089 iterações) | 100 % | PASS |
| SLO4 | p95 `GET /api/stations/{id}/ebikes` < 300 ms | 50 VUs | p95 = 3,5 ms (máx. 20,9 ms) | 3 532 | 100 % | PASS |

### Notas

- **SLO2:** o atraso é medido pelo backend (US11.4) e lido de `GET /api/kpis/technical`. O ritmo
  de 9,7 leituras/s (alvo ≥ 9,5) confirma que o simulador estava mesmo a 10 leituras/s
  (30 e-bikes, `TICK_SECONDS=3`).
- **SLO3:** 1 189 encomendas para 1 089 iterações completas: as restantes ficaram a meio quando a
  carga desceu. Os cancelamentos não contam para o p95 nem para a taxa de erros do SLO.

### Verificação negativa

Para confirmar que os *thresholds* falham quando o SLO não é cumprido, correram-se duas variantes
que terminaram com o código 99 (FAIL), como esperado:

- SLO2 com o simulador a 6 leituras/s (`TICK_SECONDS=5`): falha o ritmo mínimo.
- SLO4 com o backend limitado a `--cpus 0.05`: o p95 passa os 300 ms.
