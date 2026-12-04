# Candidatura e aprovação de estafetas (SCRUM-29 / US1.2, SCRUM-30 / US1.3)

## Intenção

Hoje só um admin pode tornar alguém estafeta, dando-lhe o papel `COURIER` à mão. As histórias
pedem o fluxo do cenário C2 das Product Specs: o estudante candidata-se com o número de estudante,
a candidatura fica pendente e a gestora do serviço aprova-a (depois da formação de segurança) ou
recusa-a. Só então o estudante passa a ver pedidos e e-bikes.

Critérios das Product Specs:

- US1.2: o número de estudante tem formato válido; o perfil fica pendente até ser aprovado (BR11);
  um candidato pendente não vê pedidos.
- US1.3: a aprovação exige os requisitos da US7.14 (a formação de segurança); um estafeta recusado
  é notificado.
- BR11: só estudantes da UA com número válido e aprovados pelo cliente institucional podem ser
  estafetas. Testes: unitários e API.

## Objetivos

- Um utilizador com sessão iniciada e sem papel `COURIER` candidata-se com o número de estudante.
- A gestora (`MANAGER`) vê as candidaturas pendentes e aprova-as ou recusa-as com um motivo.
- Na aprovação, o utilizador ganha o papel `COURIER` e o espaço do estafeta aparece-lhe sem ter de
  sair e voltar a entrar.

## Fora do âmbito

- Verificar o número junto dos serviços da UA (só se valida o formato).
- Notificações por email ou push: o estudante vê o estado e o motivo na app.
- Retirar o papel a um estafeta já aprovado (já existe em `PUT /api/users/{id}/roles`).
- Registar ou acompanhar a formação de segurança em si.

## Anti-objetivos

- Um candidato pendente ou recusado conseguir aceitar pedidos ou reservar e-bikes.
- Mexer nas verificações de papel dos módulos `orders` e `rentals`.

## Abordagens consideradas

- **A — Registo de candidatura; o papel só é dado na aprovação (escolhida).** Nova tabela
  `courier_applications` no módulo `accounts`. As verificações `hasRole('COURIER')` existentes
  continuam a garantir que um pendente não vê pedidos, sem código novo nos outros módulos.
- **B — Papel `COURIER_CANDIDATE`.** Mais pequena, mas o número de estudante, o motivo da recusa e
  o histórico ficam sem sítio, e um papel passa a fazer de estado. Rejeitada.
- **C — Dar `COURIER` logo e verificar "aprovado" em cada endpoint de estafeta.** Toca no despacho
  e nos usos; uma verificação esquecida deixa pendentes trabalhar. Rejeitada.

## Desenho

### Dados (migração `V13__courier_applications.sql`)

`courier_applications`: `id`, `user_id` (FK `users`), `student_number` (VARCHAR 6), `status`
(`PENDING`, `APPROVED`, `REJECTED`), `applied_at`, `decided_at`, `decided_by` (FK `users`),
`rejection_reason`. Índice único parcial: uma candidatura `PENDING` por utilizador. Semente: 3
candidaturas pendentes de clientes existentes (Product Specs 3.4: "3 candidaturas pendentes").

### Regras

- **Número de estudante (BR11):** 5 ou 6 algarismos. Fronteiras testadas: 4 recusa, 5 aceita,
  6 aceita, 7 recusa; letras ou espaços recusam.
- Não se pode candidatar quem já é `COURIER` nem quem já tem uma candidatura pendente (409).
- Quem foi recusado pode candidatar-se outra vez (cria uma nova candidatura).
- **Aprovação (US1.3):** só de candidaturas `PENDING`. Se `safetyTrainingRequired` estiver ativo
  nas regras de uso (`UsageRulesService.current()`), a gestora tem de confirmar que a formação foi
  feita; sem a confirmação, 422. Aprovar junta `COURIER` aos papéis do utilizador, na mesma
  transação.
- **Recusa:** só de `PENDING`, com motivo obrigatório.
- Datas pelo `Clock` injetado.

### API (problem details RFC 9457 nos erros)

| Método e caminho | Quem | Faz |
|---|---|---|
| `POST /api/courier-applications` | com sessão | candidata-se `{studentNumber}` → 201 |
| `GET /api/courier-applications/mine` | com sessão | a última candidatura do próprio, ou 404 |
| `GET /api/courier-applications?status=PENDING` | `MANAGER` | lista, com nome e email do candidato |
| `POST /api/courier-applications/{id}/approve` | `MANAGER` | `{safetyTrainingDone}` → 200 |
| `POST /api/courier-applications/{id}/reject` | `MANAGER` | `{reason}` → 200 |
| `POST /api/auth/refresh` | com sessão | novo token com os papéis atuais |

O refresh é necessário porque os papéis vão dentro do token: sem ele, o aprovado só via o espaço do
estafeta depois de sair e entrar.

### Frontend

- **Espaço do cliente:** um cartão "Quero ser estafeta" com o campo do número de estudante. Depois
  de submeter, mostra "Candidatura pendente"; se recusada, "Recusada: <motivo>" e a opção de
  voltar a candidatar-se. Quando passa a aprovada, a app pede um token novo e o utilizador passa a
  ter os dois espaços (cliente e estafeta) e o seletor.
- **Espaço de gestão (MANAGER):** painel "Candidaturas a estafeta" com as pendentes (nome, número,
  data), uma caixa "Formação de segurança concluída" e os botões Aprovar e Recusar (este pede o
  motivo).

### Testes

- Unitários: formato do número nas fronteiras (BR11); transições da candidatura (só de `PENDING`;
  aprovação exige a formação quando a regra está ativa e não a exige quando está desligada).
- Controladores (`@WebMvcTest`): códigos 201/404/409/422 e acesso por papel (403 para não-gestores).
- Integração: migração e índice único (duas pendentes do mesmo utilizador falham).
- Gherkin `candidatura-estafeta.feature` (`@SCRUM-29`) e `aprovacao-estafeta.feature`
  (`@SCRUM-30`), cenários com `@BR11`: candidato pendente não recebe pedidos; aprovado passa a
  poder; recusado vê o motivo; aprovação sem formação é recusada. As Test keys do Xray juntam-se
  depois do primeiro import na `main`, como diz o AGENTS.md.
- Frontend (Vitest): o cartão nos três estados e o painel da gestora.

## Decisões do construtor

Nomes de classes, a forma exata dos DTOs, textos dos ecrãs e o estilo dos componentes, seguindo o
que já existe (`Tabs`, `.panel`, `api.ts`).

## Entrega

Um ramo `feature/SCRUM-29-courier-application`, com commits separados por história, e um PR para
`dev`.
