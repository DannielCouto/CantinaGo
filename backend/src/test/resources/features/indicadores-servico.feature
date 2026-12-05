# language: pt
@SCRUM-63 @US11.1
Funcionalidade: Indicadores do serviço

  Contexto:
    Dado que hoje é "2026-12-20T18:00:00Z"

  @SCRUM-594
  Cenário: A gestora vê as entregas, o tempo médio e a taxa de cancelamento do mês
    Dado que em dezembro houve os pedidos:
      | estado    | pronto               | entregue             |
      | entregue  | 2026-12-03T12:00:00Z | 2026-12-03T12:10:00Z |
      | entregue  | 2026-12-04T12:00:00Z | 2026-12-04T12:20:00Z |
      | cancelado |                      |                      |
      | pago      |                      |                      |
    E que "marta@ua.test" entrou na aplicação
    Quando consulta os indicadores de "2026-12"
    Então vê 2 entregas com um tempo médio de 15 minutos
    E vê uma taxa de cancelamento de 25 %

  @SCRUM-595
  Cenário: Só a gestora vê os indicadores
    Dado que "sofia@ua.test" entrou na aplicação
    Quando consulta os indicadores de "2026-12"
    Então a consulta dos indicadores é recusada por falta de permissão
