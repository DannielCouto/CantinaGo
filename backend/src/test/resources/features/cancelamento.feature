# language: pt
@SCRUM-37 @US3.4
Funcionalidade: Cancelar o pedido antes da preparação

  Contexto:
    Dado que são 11:00 de terça-feira

  @SCRUM-149
  Cenário: Cancelar um pedido pago devolve o dinheiro
    Dado que a cliente "Inês" pagou um pedido da "Cantina do Crasto" para as 13:00
    Quando a cliente "Inês" cancela o pedido
    Então o pedido de "Inês" fica "cancelado"
    E o pagamento do pedido de "Inês" é reembolsado

  @SCRUM-150
  Cenário: Depois de pronto já não se cancela
    Dado que a cliente "Inês" pagou um pedido da "Cantina do Crasto" para as 13:00
    E o pedido de "Inês" está pronto
    Quando a cliente "Inês" cancela o pedido
    Então o pedido é recusado com o estado 409
    E o pedido de "Inês" fica "pronto"
