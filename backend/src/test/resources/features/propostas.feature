# language: pt
@SCRUM-49 @US6.3
Funcionalidade: Propor pedidos tendo em conta a distância e a bateria da e-bike

  @BR18 @SCRUM-847
  Esquema do Cenário: Só é proposto um pedido que a bateria consegue completar
    Dado que o estafeta "Tiago" tem em uso uma e-bike do tipo "normal"
    E que a e-bike do estafeta "Tiago" está junto a "Cantina do Crasto" com <bateria> % de bateria
    E que o pedido "P-201" de "Cantina do Crasto" está pronto para entregar a 5 km dali
    Então <resultado>

    Exemplos:
      | bateria | resultado                                         |
      | 12      | o pedido "P-201" é proposto ao estafeta "Tiago"   |
      | 11      | não é proposto nenhum pedido ao estafeta "Tiago"  |

  @SCRUM-848
  Cenário: Para a mesma hora de entrega, primeiro o ponto de venda mais perto
    Dado que o estafeta "Tiago" tem em uso uma e-bike do tipo "normal"
    E que a e-bike do estafeta "Tiago" está junto a "Snack-bar do DETI" com 80 % de bateria
    E que o pedido "P-301" de "Cantina do Crasto" está pronto para as 13:00
    E que o pedido "P-302" de "Snack-bar do DETI" está pronto para as 13:00
    Então o pedido "P-302" é proposto ao estafeta "Tiago"

  @SCRUM-849
  Cenário: Um pedido para mais cedo passa à frente de um ponto de venda mais perto
    Dado que o estafeta "Tiago" tem em uso uma e-bike do tipo "normal"
    E que a e-bike do estafeta "Tiago" está junto a "Snack-bar do DETI" com 80 % de bateria
    E que o pedido "P-301" de "Cantina do Crasto" está pronto para as 12:45
    E que o pedido "P-302" de "Snack-bar do DETI" está pronto para as 13:00
    Então o pedido "P-301" é proposto ao estafeta "Tiago"
