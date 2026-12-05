# language: pt
@SCRUM-42 @US4.1 @US4.2
Funcionalidade: Gerir os pedidos no ponto de venda

  Contexto:
    Dado que são 11:00 de terça-feira

  @SCRUM-41 @SCRUM-128
  Cenário: A fila mostra os pedidos pagos pela hora de recolha
    Dado que a cliente "Inês" pagou um pedido da "Cantina do Crasto" para as 13:00
    E que a cliente "Rui" pagou um pedido da "Cantina do Crasto" para as 12:30
    E que "fernanda@ua.test" entrou na aplicação
    Quando consulta a fila da "Cantina do Crasto"
    Então a fila tem os pedidos de "Rui" e "Inês", por esta ordem

  @SCRUM-41 @SCRUM-125
  Cenário: Um pedido por pagar não aparece na fila
    Dado que a cliente "Inês" entrou na aplicação
    E que a cliente "Inês" tem um pedido por pagar
    E que "fernanda@ua.test" entrou na aplicação
    Quando consulta a fila da "Cantina do Crasto"
    Então a fila está vazia

  @SCRUM-127
  Cenário: Marcar um pedido como pronto
    Dado que a cliente "Inês" pagou um pedido da "Cantina do Crasto" para as 13:00
    E que "fernanda@ua.test" entrou na aplicação
    Quando marca o pedido de "Inês" como pronto
    Então o pedido de "Inês" fica "pronto"

  @SCRUM-545
  Cenário: Os estafetas são avisados de um pedido pronto
    Dado que o estafeta "Tiago" tem em uso uma e-bike do tipo "normal"
    E que a cliente "Inês" pagou um pedido da "Cantina do Crasto" para as 13:00
    Então o estafeta "Tiago" é avisado de 0 pedidos prontos
    Quando "fernanda@ua.test" entra na aplicação e marca o pedido de "Inês" como pronto
    Então o estafeta "Tiago" é avisado de 1 pedido pronto

  @SCRUM-126
  Cenário: O staff de outro ponto de venda não marca o pedido
    Dado que a cliente "Inês" pagou um pedido da "Cantina do Crasto" para as 13:00
    E que "staff5@ua.test" entrou na aplicação
    Quando marca o pedido de "Inês" como pronto
    Então o pedido é recusado com o estado 403
    E o pedido de "Inês" fica "pago"
