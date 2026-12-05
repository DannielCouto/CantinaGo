# Painel de indicadores (SCRUM-63 US11.1 + SCRUM-585 US11.3)

## Intenção

A Marta (gestora do serviço, papel MANAGER) abre no fim do mês um painel de indicadores no
espaço Gestão (cenário C5): vê como correu o serviço de entregas e avalia o operador da frota
(MoveLeve) face ao SLA. As US11.3/US11.4 são "Must" da I4 e estão no checkpoint ("quality
dashboards"); a US11.1 é "Should" e partilha o mesmo painel.

**Objetivos:** um endpoint e um painel com os indicadores do serviço e da frota para um mês.
**Não objetivos:** métricas técnicas (US11.4, SCRUM-586), pratos mais pedidos (US11.2),
horas com falta de estafetas (depende da US5.x), histórico de estados das e-bikes, meta de
disponibilidade configurável, gráficos elaborados.
**Anti-objetivo:** indicadores que parecem certos mas misturam períodos ou contam pedidos de
outro mês.

## Abordagens

- **A (escolhida).** Cada módulo calcula os seus números e expõe-os por uma interface Java; o
  `backoffice` junta-os num só endpoint. Respeita a regra "módulos falam por interfaces"
  (AGENTS.md); cada cálculo testa-se no seu módulo.
- B. Um serviço com SQL sobre as tabelas de todos os módulos: mais rápido, mas lê tabelas de
  outros módulos e quebra o monólito modular.
- C. Um endpoint por módulo e o frontend junta: quatro chamadas, lógica no browser.

**Inversão de dependências (decisão minha):** `orders`, `rentals`, `maintenance` e `fleet` já
dependem do `backoffice` (regras). Para não criar ciclos, as interfaces e os records ficam no
`backoffice`, e cada módulo fornece uma implementação (`@Component`). O `backoffice` não importa
nada dos outros módulos.

## "Disponibilidade face ao SLA" (decisão do utilizador: opção 1)

Cumprimento do SLA dos tickets (BR9: 24 h normal, 4 h crítico) no mês, com a lista dos tickets
fechados depois do prazo, mais a disponibilidade da frota no momento. Não há histórico de
estados nem meta de disponibilidade.

## API

`GET /api/kpis?month=2026-12`, só MANAGER (403 aos outros, 401 sem token).

- `month` opcional; por omissão, o mês atual no calendário de Lisboa (`CatalogService.LISBON`).
- Período: `[início do mês em Lisboa, min(fim do mês, agora))`, com o `Clock` injetado.
- Mês futuro ou formato inválido → 400 (problem details).

Resposta:

```json
{
  "month": "2026-12", "from": "...", "to": "...",
  "service": {
    "deliveries": 42, "averageDeliveryMinutes": 18.5,
    "ordersCreated": 50, "cancelled": 3, "cancellationRate": 0.06
  },
  "fleet": {
    "ebikes": 20, "availableNow": 17, "availabilityNow": 0.85,
    "utilisation": 0.12,
    "rentals": 61, "rentalsPerDay": [{ "date": "2026-12-01", "count": 4 }],
    "ticketsClosed": 9, "ticketsWithinSla": 8, "slaCompliance": 0.889,
    "averageRepairMinutes": 190.0, "maxRepairMinutes": 300,
    "lateTickets": [{ "id": 7, "ebikeCode": "EB-012", "severity": "CRITICAL",
                      "openedAt": "...", "slaDeadline": "...", "closedAt": "..." }]
  }
}
```

Taxas entre 0 e 1; médias e taxas são `null` quando o denominador é 0 (o painel mostra "—").

## Definições

| Indicador | Definição | Módulo |
|---|---|---|
| Entregas | pedidos com `delivered_at` no período | orders |
| Tempo médio de entrega | média de `delivered_at − ready_at` dessas entregas (os pedidos são agendados; contar desde a criação incluiria horas de espera) | orders |
| Taxa de cancelamento | pedidos criados no período e cancelados ÷ pedidos criados no período (não há `cancelled_at`) | orders |
| Utilização | minutos em uso no período (cada uso recortado ao período; uso ativo conta até "agora") ÷ (e-bikes não retiradas × minutos do período) | rentals + fleet |
| Usos por dia | usos iniciados no período, por dia de Lisboa; todos os dias do período, incluindo os de 0 | rentals |
| Tempo de reparação | média e máximo de `closed_at − opened_at` dos tickets fechados no período | maintenance |
| Cumprimento do SLA | tickets fechados no período até ao prazo ÷ tickets fechados no período; lista dos atrasados, críticos primeiro, depois por atraso | maintenance |
| Disponibilidade agora | e-bikes não retiradas e fora de manutenção ÷ e-bikes não retiradas | fleet |

## Frontend

Painel "Indicadores" (`KpiPanel.tsx`) no topo do `ManagementSpace`, só para MANAGER: seletor de
mês (`<input type="month">`, máx. o mês atual), dois blocos (Serviço, Frota) com cartões de
números, a lista de usos por dia como barras simples em CSS e a tabela de tickets fora do SLA.

## Testes

- Unitários dos cálculos em cada módulo, nos limites: período vazio (nulls), ticket fechado
  exatamente no prazo (cumpre), um minuto depois (falha), uso que atravessa o início do mês
  (recortado), uso ativo, pedido criado no mês anterior e cancelado agora (não conta).
- `@WebMvcTest` do controller: 200 para MANAGER, 403 para outro papel, 401 sem token, 400 para
  mês futuro e formato inválido.
- IT com Testcontainers do endpoint sobre dados semeados no teste.
- Gherkin `indicadores-servico.feature` (`@SCRUM-63 @US11.1`) e `indicadores-frota.feature`
  (`@SCRUM-585 @US11.3`, cenário de SLA com `@BR9`).
- Vitest do `KpiPanel` e da sua presença no espaço Gestão.

## Fica para quem implementa

Nomes das interfaces e records, consultas JPA de agregação em cada módulo, estilo dos cartões
(reutilizar as classes CSS existentes).
