# language: pt
@SCRUM-62
Funcionalidade: Reportar um incidente e receber apoio da assistência

  Contexto:
    Dado que são 11:00 de terça-feira
    E que a cliente "Inês" fez um pedido com entrega em "edifício 4, gabinete 4.2.15"
    E o estafeta "Tiago" aceitou o pedido
    Quando o estafeta "Tiago" reporta que o cliente está ausente

  @SCRUM-734
  Cenário: A assistência vê o incidente e de quem é o pedido
    Então a operadora "Sofia" vê o incidente "Ninguém abre a porta" no topo, com o email "ines@ua.test"

  @BR14 @SCRUM-735
  Cenário: A assistência confirma a entrega sem o código do cliente
    Quando a operadora "Sofia" confirma a entrega sem código
    Então esse pedido fica "entregue", fechado pela operadora "Sofia"
    E o estafeta "Tiago" deixa de ter o pedido em mãos
    E os ganhos do estafeta "Tiago" aumentam 1.50 €

  @BR14 @SCRUM-736
  Cenário: A assistência cancela o pedido e o cliente é reembolsado
    Quando a operadora "Sofia" cancela o pedido
    Então esse pedido fica "cancelado", fechado pela operadora "Sofia"
    E o cliente recebe o dinheiro de volta
    E o estafeta "Tiago" deixa de ter o pedido em mãos
    E os ganhos do estafeta "Tiago" não mudam
