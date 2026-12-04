# language: pt
@SCRUM-57 @US9.1
Funcionalidade: Taxa de entrega e ganhos do estafeta

  Contexto:
    Dado que são 11:00 de terça-feira

  @BR13 @BR14 @SCRUM-122
  Esquema do Cenário: Taxa e ganho dependem da zona
    Dado que a cliente "Inês" fez um pedido com entrega em <local>
    E o estafeta "Tiago" aceitou o pedido
    Quando o estafeta "Tiago" confirma a entrega
    Então a taxa de entrega cobrada foi <taxa> €
    E os ganhos do estafeta "Tiago" aumentam <taxa> €

    Exemplos:
      | local                          | taxa |
      | "edifício 4, gabinete 4.2.15"  | 1.50 |
      | "uma morada a 1,5 km"          | 2.50 |

  @BR14 @SCRUM-123
  Cenário: Pedido cancelado não gera ganho
    Dado que o pedido "P-300" foi aceite pelo estafeta "Tiago"
    Quando o pedido "P-300" é cancelado
    Então os ganhos do estafeta "Tiago" não mudam
