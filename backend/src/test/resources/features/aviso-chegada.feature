# language: pt
@SCRUM-39 @US3.6
Funcionalidade: Aviso de chegada do estafeta

  Contexto:
    Dado que o estafeta "Tiago" tem em uso uma e-bike do tipo "normal"

  @SCRUM-982
  Esquema do Cenário: A cliente é avisada quando a e-bike do estafeta chega perto
    Dado que o estafeta "Tiago" recolheu o pedido "P-101" do cliente "Inês"
    E que a e-bike do estafeta "Tiago" foi vista a <metros> m do destino do pedido "P-101" há <segundos> segundos
    Quando a cliente "Inês" consulta o pedido "P-101"
    Então <aviso>

    Exemplos:
      | metros | segundos | aviso                                     |
      | 300    | 0        | a cliente vê que o estafeta está a chegar |
      | 301    | 0        | a cliente não vê o estafeta a chegar      |
      | 100    | 120      | a cliente vê que o estafeta está a chegar |
      | 100    | 121      | a cliente não vê o estafeta a chegar      |

  @SCRUM-981
  Cenário: Antes da recolha não há aviso, mesmo com o estafeta perto
    Dado que o pedido "P-102" foi aceite pelo estafeta "Tiago"
    E que a e-bike do estafeta "Tiago" foi vista a 50 m do destino do pedido "P-102" há 0 segundos
    Quando a cliente "Inês" consulta o pedido "P-102"
    Então a cliente não vê o estafeta a chegar
