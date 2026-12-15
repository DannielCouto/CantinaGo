# Testes de carga k6 (SCRUM-1134)

Um script [k6](https://grafana.com/docs/k6/) por SLO do Product Specs (4.2), com os alvos como
*thresholds*: quando um SLO não é cumprido, o k6 termina com o código 99.

| SLO | Alvo | Script | Carga |
|---|---|---|---|
| SLO1 | p95 de `POST /api/reservations` < 500 ms | [`slo1-reservations.js`](slo1-reservations.js) | 50 utilizadores concorrentes |
| SLO2 | Atraso entre leitura e atualização do estado < 5 s | [`slo2-telemetry.js`](slo2-telemetry.js) | 10 leituras/s do simulador |
| SLO3 | p95 de `POST /api/orders` < 800 ms e erros < 1 % | [`slo3-orders.js`](slo3-orders.js) | 100 utilizadores concorrentes |
| SLO4 | p95 de `GET /api/stations/{id}/ebikes` < 300 ms | [`slo4-station-ebikes.js`](slo4-station-ebikes.js) | 50 utilizadores concorrentes |

Cada teste sobe a carga em 15 s, mantém-na durante `HOLD` (1 min por omissão) e desce em 5 s.
Todos exigem também que mais de 99 % das verificações passem, para que respostas rápidas mas
erradas (401, 500) não contem como sucesso.

O SLO1 e o SLO4 precisam de e-bikes reserváveis. Se nenhuma estação tiver uma, a preparação falha e o
k6 termina com o código 107, antes de criar contas: as respostas seriam listas vazias e o teste
passaria sem medir nada. Nesse caso ignorar as linhas PASS do resumo.

## O que cada teste faz

- **SLO1:** cada utilizador virtual é um estafeta (cada estafeta só pode ter uma reserva ativa).
  Consulta as e-bikes reserváveis de uma estação, reserva uma e cancela a reserva, para a e-bike
  voltar a ficar livre. Um 409 (a e-bike foi reservada por outro estafeta entretanto) é uma resposta
  válida e conta para o p95.
- **SLO2:** o k6 não fala MQTT sem uma build própria, por isso a carga vem do simulador: 30 e-bikes a
  cada 3 s dão 10 leituras/s. O backend mede o atraso de cada leitura (US11.4); o teste lê-o de
  `GET /api/kpis/technical` e verifica também que o ritmo foi mesmo de 10 leituras/s.
- **SLO3:** cada utilizador virtual é um cliente que encomenda um prato para uma sala do campus e
  depois cancela o pedido (US3.4), para não encher as filas dos pontos de venda. A preparação
  procura uma hora de entrega que as regras aceitem (antecedência BR15, horários BR16, ementa do
  dia), por isso o teste corre em qualquer dia e a qualquer hora.
- **SLO4:** consultas anónimas às e-bikes reserváveis de estações ao acaso, com e sem filtro de tipo.

Os testes 1 e 3 criam contas sintéticas novas em cada execução (`k6-<instante>-…@ua.test`), pela
importação CSV do administrador. Correm contra um ambiente de teste ou de demonstração, nunca contra
dados reais.

## Correr

Com a stack a correr e o simulador a 10 leituras/s (para o SLO2):

```bash
TICK_SECONDS=3 docker compose up -d --build --wait

for s in slo1-reservations slo2-telemetry slo3-orders slo4-station-ebikes; do
  docker run --rm --user "$(id -u)" --network cantinago_default -e BASE_URL=http://frontend \
    -v "$PWD/k6:/scripts" -w /scripts grafana/k6 run $s.js
done
```

Com o k6 instalado localmente: `cd k6 && k6 run slo1-reservations.js` (por omissão contra
`http://localhost`).

| Variável | Por omissão | Para quê |
|---|---|---|
| `BASE_URL` | `http://localhost` | Onde a stack responde (o Nginx também encaminha `/api`) |
| `HOLD` | `1m` | Tempo com a carga máxima |
| `ADMIN_EMAIL`, `ADMIN_PASSWORD` | `admin@ua.test`, `cantinago` | Administrador que cria as contas de teste (num deploy partilhado, passar as credenciais desse ambiente) |

O resumo de cada execução fica em `k6/results/<script>.json`, sem os dados da preparação
(`setup_data`), que incluem os tokens de sessão das contas de teste.

### Quando correr

- **Depois de cada deploy no ambiente de teste:** o `cd.yml` corre o SLO4 e o SLO2 no próprio servidor
  (nunca em produção). Os tempos não incluem a rede: servem para detetar regressões e comparam-se com
  os da execução no ambiente de teste em [`RESULTS.md`](RESULTS.md), não com os medidos por VPN.
- **Antes de cada entrega:** os quatro, em Actions → *Load tests* → *Run workflow*
  ([`load-tests.yml`](../.github/workflows/load-tests.yml)), contra o ambiente de teste. Correm também no
  servidor, que também tem a produção; não usar durante uma demonstração. O SLO1 e o SLO3 criam contas,
  reservas e encomendas, por isso não correm em cada deploy; no fim, mesmo que um teste falhe,
  [`cleanup.sh`](cleanup.sh) apaga-as.

Quem correr o SLO1 ou o SLO3 de outra máquina tem de limpar os dados no servidor, com
`COMPOSE_PROJECT_NAME=cantinago-test k6/cleanup.sh`. Numa stack local basta `k6/cleanup.sh`.

Nos dois ambientes do servidor o simulador já corre com `TICK_SECONDS=3` (`docker-compose.prod.yml`).

## Resultados

Ver [`RESULTS.md`](RESULTS.md): ambiente de teste (`results/deploy-test/`), ambiente de deploy antes
da separação teste/produção, no próprio servidor (`results/deploy-server/`) e por VPN
(`results/deploy/`), e stack local (`results/`).
