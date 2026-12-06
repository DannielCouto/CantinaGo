# language: pt
@SCRUM-58 @US9.2
Funcionalidade: Dar gorjeta ao estafeta

  Contexto:
    Dado que são 11:00 de terça-feira
    E que a cliente "Inês" fez um pedido com entrega em "edifício 4, gabinete 4.2.15"
    E o estafeta "Tiago" aceitou o pedido
    E o estafeta "Tiago" confirma a entrega

  @BR14 @SCRUM-977
  Cenário: A gorjeta vai toda para o estafeta
    Quando a cliente "Inês" dá 1.00 € de gorjeta ao estafeta
    Então foi cobrada uma gorjeta de 1.00 € no gateway de pagamento
    E os ganhos do estafeta "Tiago" aumentam 2.50 €

  @SCRUM-979
  Esquema do Cenário: A gorjeta vai de 0,50 € a 10,00 €
    Quando a cliente "Inês" dá <valor> € de gorjeta ao estafeta
    Então a gorjeta responde com o estado <estado>

    Exemplos:
      | valor | estado |
      | 0.49  | 400    |
      | 0.50  | 200    |
      | 10.00 | 200    |
      | 10.01 | 400    |

  @SCRUM-978
  Cenário: Uma entrega só recebe uma gorjeta
    Dado que a cliente "Inês" deu 1.00 € de gorjeta ao estafeta
    Quando a cliente "Inês" dá 2.00 € de gorjeta ao estafeta
    Então a gorjeta responde com o estado 409
    E os ganhos do estafeta "Tiago" aumentam 2.50 €

  @BR14 @SCRUM-976
  Cenário: Uma gorjeta recusada pelo gateway não conta
    Dado que o gateway de pagamento recusa as cobranças
    Quando a cliente "Inês" dá 1.00 € de gorjeta ao estafeta
    Então a gorjeta responde com o estado 402
    E os ganhos do estafeta "Tiago" aumentam 1.50 €
