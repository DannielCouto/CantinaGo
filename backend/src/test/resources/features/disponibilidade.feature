# language: pt
@SCRUM-44 @US5.1
Funcionalidade: Ligar e desligar o estado "disponível"

  @SCRUM-860
  Cenário: Estafeta indisponível não recebe pedidos
    Dado que o estafeta "Tiago" tem em uso uma e-bike do tipo "normal"
    E que o pedido "P-101" está pronto
    Quando o estafeta "Tiago" desliga o estado "disponível"
    Então não é proposto nenhum pedido ao estafeta "Tiago"

  @SCRUM-858
  Cenário: Ao voltar a ligar o estado recebe pedidos outra vez
    Dado que o estafeta "Tiago" tem em uso uma e-bike do tipo "normal"
    E que o pedido "P-101" está pronto
    E que o estafeta "Tiago" desligou o estado "disponível"
    Quando o estafeta "Tiago" liga o estado "disponível"
    Então o pedido "P-101" é proposto ao estafeta "Tiago"

  @SCRUM-859
  Cenário: Desligar com um pedido proposto liberta-o para outros estafetas
    Dado que o pedido "P-101" foi proposto ao estafeta "Tiago"
    Quando o estafeta "Tiago" desliga o estado "disponível"
    Então o pedido "P-101" deixa de estar proposto ao estafeta "Tiago"
    E volta a estar disponível para outros estafetas
