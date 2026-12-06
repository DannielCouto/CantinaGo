# language: pt
@SCRUM-59 @US9.3
Funcionalidade: Gerar os pagamentos dos estafetas

  Contexto:
    Dado que hoje é "2026-12-05T10:00:00Z"

  @BR14 @SCRUM-855
  Cenário: A gestora gera os pagamentos do mês, com as gorjetas incluídas
    Dado que o estafeta "Tiago" entregou a "2026-11-03" um pedido com taxa 1.50 € e gorjeta 0.50 €
    E que o estafeta "Tiago" entregou a "2026-11-20" um pedido com taxa 2.50 € e gorjeta 0.00 €
    E que o estafeta "Tiago" entregou a "2026-12-01" um pedido com taxa 1.50 € e gorjeta 1.00 €
    Quando a gestora "Marta" gera os pagamentos do mês que começa a "2026-11-01"
    Então o pagamento do estafeta "Tiago" é de 4.50 € por 2 entregas
    E o estafeta "Tiago" vê na app um pagamento de 4.50 € do mês que começa a "2026-11-01"

  @SCRUM-856
  Cenário: Os pagamentos de um período não se geram duas vezes
    Dado que a gestora "Marta" gerou os pagamentos do mês que começa a "2026-11-01"
    Quando a gestora "Marta" gera os pagamentos do mês que começa a "2026-11-01"
    Então o pedido é recusado com o estado 409

  @BR14 @SCRUM-853
  Cenário: Uma entrega paga na semana não volta a ser paga no mês
    Dado que o estafeta "Tiago" entregou a "2026-11-24" um pedido com taxa 1.50 € e gorjeta 0.00 €
    E que o estafeta "Tiago" entregou a "2026-11-10" um pedido com taxa 2.50 € e gorjeta 0.00 €
    E que a gestora "Marta" gerou os pagamentos da semana que começa a "2026-11-23"
    Quando a gestora "Marta" gera os pagamentos do mês que começa a "2026-11-01"
    Então o pagamento do estafeta "Tiago" é de 2.50 € por 1 entregas

  @SCRUM-854
  Cenário: Um período que ainda não acabou não se paga
    Quando a gestora "Marta" gera os pagamentos da semana que começa a "2026-11-30"
    Então o pedido é recusado com o estado 400
