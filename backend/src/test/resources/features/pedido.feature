# language: pt
@SCRUM-34 @US3.1 @US3.3
Funcionalidade: Criar pedido com local de entrega e pagar

  Contexto:
    Dado que são 11:00 de terça-feira
    E que a cliente "Inês" entrou na aplicação

  @BR10 @SCRUM-109
  Esquema do Cenário: Validar a zona de serviço
    Dado que a cliente "Inês" tem no carrinho um prato da "Cantina de Santiago"
    Quando indica uma morada a <distancia> km do campus
    Então o pedido é <resultado>

    Exemplos:
      | distancia | resultado |
      | 2.0       | aceite    |
      | 2.1       | recusado  |

  @BR13 @SCRUM-51 @SCRUM-110
  Esquema do Cenário: A taxa de entrega depende da zona
    Dado que a cliente "Inês" tem no carrinho um prato da "Cantina do Crasto"
    Quando indica <local>
    Então a taxa de entrega do pedido é <taxa> €

    Exemplos:
      | local                                   | taxa |
      | a sala "4.2.15" do "Edifício 4 — DETI"  | 1.50 |
      | uma morada a 1.5 km do campus           | 2.50 |

  @SCRUM-36 @SCRUM-38 @SCRUM-107
  Cenário: Pagamento aceite no sandbox
    Dado que a cliente "Inês" tem um pedido por pagar
    Quando paga com "MB WAY"
    Então o pedido fica "pago"

  @SCRUM-36 @SCRUM-38 @SCRUM-108
  Cenário: Pagamento recusado no sandbox
    Dado que a cliente "Inês" tem um pedido por pagar
    E que o gateway de pagamento recusa as cobranças
    Quando paga com "cartão"
    Então o pedido fica "por pagar"
