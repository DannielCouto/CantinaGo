# language: pt
@SCRUM-45 @US5.2
Funcionalidade: Indicar os tempos livres na semana

  @SCRUM-850
  Cenário: O estafeta indica os tempos livres da semana
    Quando o estafeta "Tiago" indica os tempos livres:
      | dia           | início | fim   |
      | quarta-feira  | 12:00  | 13:30 |
      | segunda-feira | 14:00  | 18:00 |
      | quarta-feira  | 10:00  | 12:00 |
    Então os tempos livres do estafeta "Tiago" são:
      | dia           | início | fim   |
      | segunda-feira | 14:00  | 18:00 |
      | quarta-feira  | 10:00  | 12:00 |
      | quarta-feira  | 12:00  | 13:30 |

  @SCRUM-851
  Cenário: Tempos livres sobrepostos são recusados e a semana anterior mantém-se
    Dado que o estafeta "Tiago" indicou os tempos livres:
      | dia           | início | fim   |
      | segunda-feira | 14:00  | 18:00 |
    Quando o estafeta "Tiago" indica os tempos livres:
      | dia         | início | fim   |
      | terça-feira | 14:00  | 16:00 |
      | terça-feira | 15:00  | 17:00 |
    Então o pedido é recusado com o estado 400
    E os tempos livres do estafeta "Tiago" são:
      | dia           | início | fim   |
      | segunda-feira | 14:00  | 18:00 |

  @SCRUM-852
  Cenário: Os tempos livres são um plano e não impedem as propostas
    Dado que o estafeta "Tiago" tem em uso uma e-bike do tipo "normal"
    E que o pedido "P-101" está pronto
    E que o estafeta "Tiago" indicou os tempos livres:
      | dia     | início | fim   |
      | domingo | 08:00  | 09:00 |
    Então o pedido "P-101" é proposto ao estafeta "Tiago"
