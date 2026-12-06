# language: pt
@SCRUM-48 @US6.2
Funcionalidade: Agrupar pedidos para o mesmo destino

  Contexto:
    Dado que são 11:00 de terça-feira
    E que o estafeta "Tiago" tem em uso uma e-bike do tipo "normal"
    E que o pedido "P-101" está pronto para o edifício 4 às 13:00
    E o estafeta "Tiago" aceitou o pedido "P-101" que lhe foi proposto

  @SCRUM-994
  Cenário: Um segundo pedido para o mesmo edifício vem logo a seguir
    Dado que o pedido "P-102" está pronto para o edifício 2 às 12:50
    E que o pedido "P-103" está pronto para o edifício 4 às 13:10
    Então é proposto ao estafeta "Tiago" o pedido "P-103", na mesma viagem que o pedido "P-101"

  @SCRUM-993
  Esquema do Cenário: Só se junta um pedido para entregar até 15 minutos de diferença
    Dado que o pedido "P-102" está pronto para o edifício 2 às 12:50
    E que o pedido "P-103" está pronto para o edifício 4 às <hora>
    Então o pedido <proposto> é proposto ao estafeta "Tiago"

    Exemplos:
      | hora  | proposto |
      | 13:15 | "P-103"  |
      | 13:16 | "P-102"  |

  @SCRUM-995
  Cenário: Depois de recolher o pedido já não se junta outro
    Dado que o staff entregou o pedido "P-101" ao estafeta "Tiago"
    E que o pedido "P-102" está pronto para o edifício 2 às 12:50
    E que o pedido "P-103" está pronto para o edifício 4 às 13:10
    Então o pedido "P-102" é proposto ao estafeta "Tiago"
