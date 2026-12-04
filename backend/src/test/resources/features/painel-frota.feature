# language: pt
@SCRUM-56 @US7.3
Funcionalidade: Painel da frota

  @SCRUM-112
  Cenário: A gestora vê o estado, a bateria e a estação de cada e-bike
    Dado que "marta@ua.test" entrou na aplicação
    Quando consulta a frota
    Então vê a e-bike "EB-05" em "manutenção" na estação "DETI (edifício 4)" com 55 % de bateria

  @BR9 @SCRUM-113
  Cenário: Tickets que ultrapassaram o SLA aparecem destacados
    Dado que a e-bike "EB-07" está em "manutenção" com um ticket atribuído ao técnico "João"
    E passam 5 horas
    E que "marta@ua.test" entrou na aplicação
    Quando consulta os tickets abertos
    Então o ticket da e-bike "EB-07" aparece com o SLA ultrapassado
