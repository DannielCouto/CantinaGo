# language: pt
@SCRUM-30 @US1.3
Funcionalidade: Aprovação de estafetas

  @BR11 @SCRUM-598
  Cenário: A gestora aprova um candidato com a formação feita
    Dado que "ines@ua.test" se candidatou a estafeta
    E que "marta@ua.test" entrou na aplicação
    Quando aprova a candidatura de "ines@ua.test" com a formação de segurança concluída
    Então "ines@ua.test" tem o papel "COURIER"

  @BR11 @SCRUM-599
  Cenário: O estafeta aprovado passa a ver pedidos
    Dado que "ines@ua.test" se candidatou a estafeta
    E que "marta@ua.test" entrou na aplicação
    E aprova a candidatura de "ines@ua.test" com a formação de segurança concluída
    Quando "ines@ua.test" procura um pedido para entregar
    Então o pedido não é recusado por falta de permissão

  @BR11 @SCRUM-597
  Cenário: Sem a formação de segurança a aprovação é recusada
    Dado que "ines@ua.test" se candidatou a estafeta
    E que "marta@ua.test" entrou na aplicação
    Quando aprova a candidatura de "ines@ua.test" sem a formação de segurança
    Então o pedido é recusado com o estado 422

  @BR11 @SCRUM-600
  Cenário: O candidato recusado vê o motivo
    Dado que "ines@ua.test" se candidatou a estafeta
    E que "marta@ua.test" entrou na aplicação
    Quando recusa a candidatura de "ines@ua.test" com o motivo "Número não corresponde a um estudante"
    E "ines@ua.test" consulta a sua candidatura
    Então a candidatura está "REJECTED" com o motivo "Número não corresponde a um estudante"
