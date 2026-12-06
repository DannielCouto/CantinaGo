# language: pt
@SCRUM-50 @US6.4
Funcionalidade: Reatribuir um pedido à mão

  Contexto:
    Dado que o estafeta "Tiago" aceitou o pedido "P-101"
    E que o estafeta "Estafeta 2" tem a e-bike "EB-08" em uso e está disponível

  @SCRUM-985
  Cenário: A gestora devolve o pedido à fila e outro estafeta recebe-o
    Quando a gestora "Marta" devolve o pedido "P-101" à fila
    Então o pedido "P-101" fica "pronto"
    E o estafeta "Tiago" já não tem o pedido "P-101" em mãos
    E não é proposto nenhum pedido ao estafeta "Tiago"
    E o pedido "P-101" é proposto ao estafeta "Estafeta 2"

  @SCRUM-984
  Cenário: O QR do primeiro estafeta deixa de servir na recolha
    Quando a gestora "Marta" devolve o pedido "P-101" à fila
    E o estafeta "Estafeta 2" aceita o pedido "P-101"
    E que "fernanda@ua.test" entrou na aplicação
    Então o QR que o estafeta "Tiago" tinha para o pedido "P-101" é recusado
    E o pedido "P-101" fica "atribuído"

  @SCRUM-987
  Cenário: Um pedido já recolhido não volta à fila
    Dado que o estafeta "Tiago" recolheu o pedido "P-102" do cliente "Inês"
    Quando a gestora "Marta" devolve o pedido "P-102" à fila
    Então a reatribuição é recusada com o estado 409
    E o pedido "P-102" fica "recolhido"

  @SCRUM-986
  Cenário: Só a gestora reatribui pedidos
    Quando a operadora "Sofia" devolve o pedido "P-101" à fila
    Então a reatribuição é recusada com o estado 403
    E o pedido "P-101" fica "atribuído"
