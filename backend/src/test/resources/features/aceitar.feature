# language: pt
@SCRUM-47 @US6.1
Funcionalidade: Aceitar pedidos

  @BR8 @SCRUM-138
  Cenário: Estafeta sem e-bike em uso não pode aceitar pedidos
    Dado que o estafeta "Tiago" está aprovado
    E que o pedido "P-101" está pronto
    Quando o estafeta "Tiago" tenta aceitar o pedido "P-101"
    Então o pedido "P-101" não lhe é atribuído

  @BR8 @SCRUM-139
  Esquema do Cenário: Limite de pedidos em simultâneo por tipo de e-bike
    Dado que o estafeta "Tiago" tem em uso uma e-bike do tipo "<tipo>"
    E tem <aceites> pedidos aceites por entregar
    E que o pedido "P-200" está pronto
    Quando o estafeta "Tiago" tenta aceitar o pedido "P-200"
    Então o pedido "P-200" <resultado>

    Exemplos:
      | tipo   | aceites | resultado         |
      | normal | 1       | é-lhe atribuído   |
      | normal | 2       | não lhe é atribuído |
      | carga  | 3       | é-lhe atribuído   |
      | carga  | 4       | não lhe é atribuído |

  @BR17 @SCRUM-140
  Cenário: Proposta sem resposta no tempo limite
    Dado que o pedido "P-300" foi proposto ao estafeta "Tiago"
    Quando passam 60 segundos sem resposta
    Então o pedido "P-300" deixa de estar proposto ao estafeta "Tiago"
    E volta a estar disponível para outros estafetas

  @BR19 @SCRUM-1293
  Esquema do Cenário: Um estafeta nunca leva o seu próprio pedido
    Dado que o estafeta "Tiago" tem em uso uma e-bike do tipo "normal"
    E que o pedido "P-400" do cliente "<cliente>" está pronto
    Quando o estafeta "Tiago" tenta aceitar o pedido "P-400"
    Então o pedido "P-400" <resultado>

    Exemplos:
      | cliente | resultado           |
      | Inês    | é-lhe atribuído     |
      | Tiago   | não lhe é atribuído |
