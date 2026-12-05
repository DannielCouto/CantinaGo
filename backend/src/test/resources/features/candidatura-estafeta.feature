# language: pt
@SCRUM-29 @US1.2
Funcionalidade: Candidatura a estafeta

  @BR11 @SCRUM-593
  Cenário: Candidatura com número de estudante válido fica pendente
    Dado que "ines@ua.test" entrou na aplicação
    Quando se candidata a estafeta com o número "104512"
    Então a sua candidatura está "PENDING"

  @BR11 @SCRUM-591
  Cenário: Número de estudante inválido é recusado
    Dado que "ines@ua.test" entrou na aplicação
    Quando se candidata a estafeta com o número "1234"
    Então o pedido é recusado com o estado 400

  @BR11 @SCRUM-592
  Cenário: Candidato pendente não vê pedidos
    Dado que "ines@ua.test" se candidatou a estafeta
    Quando "ines@ua.test" procura um pedido para entregar
    Então o pedido é recusado com o estado 403
