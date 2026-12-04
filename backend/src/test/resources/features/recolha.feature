# language: pt
@SCRUM-43 @US4.3
Funcionalidade: Entregar o saco ao estafeta lendo o QR

  Contexto:
    Dado que o pedido "P-101" foi aceite pelo estafeta "Tiago"
    E que o pedido "P-102" foi aceite pelo estafeta "Tiago"
    E que "fernanda@ua.test" entrou na aplicação

  @SCRUM-115
  Cenário: O QR certo passa o pedido a recolhido
    Quando lê o QR do pedido "P-101" para entregar o pedido "P-101"
    Então o pedido "P-101" fica "recolhido"

  @SCRUM-114
  Cenário: O QR de outro pedido é recusado
    Quando lê o QR do pedido "P-102" para entregar o pedido "P-101"
    Então o pedido é recusado com o estado 422
    E o pedido "P-101" fica "atribuído"
