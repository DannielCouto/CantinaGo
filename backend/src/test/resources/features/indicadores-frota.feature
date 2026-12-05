# language: pt
@SCRUM-585 @US11.3
Funcionalidade: Indicadores da frota

  Contexto:
    Dado que hoje é "2026-12-20T18:00:00Z"

  @BR9 @SCRUM-602
  Cenário: Um ticket crítico fechado depois do prazo conta contra o SLA
    Dado que em dezembro foram fechados os tickets:
      | e-bike | gravidade | aberto               | fechado              |
      | EB-01  | crítico   | 2026-12-02T10:00:00Z | 2026-12-02T15:00:00Z |
      | EB-02  | normal    | 2026-12-03T10:00:00Z | 2026-12-03T12:00:00Z |
    E que "marta@ua.test" entrou na aplicação
    Quando consulta os indicadores de "2026-12"
    Então o cumprimento do SLA é de 50 %
    E o ticket da e-bike "EB-01" aparece fora do SLA

  @SCRUM-601
  Cenário: A gestora vê os usos por dia
    Dado que em dezembro houve os usos:
      | e-bike | início               | fim                  |
      | EB-01  | 2026-12-02T09:00:00Z | 2026-12-02T09:30:00Z |
      | EB-02  | 2026-12-02T14:00:00Z | 2026-12-02T14:20:00Z |
      | EB-03  | 2026-12-05T11:00:00Z | 2026-12-05T11:15:00Z |
    E que "marta@ua.test" entrou na aplicação
    Quando consulta os indicadores de "2026-12"
    Então vê 3 usos no mês
    E no dia "2026-12-02" houve 2 usos
