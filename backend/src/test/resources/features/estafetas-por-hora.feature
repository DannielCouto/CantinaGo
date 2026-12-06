# language: pt
@SCRUM-46 @US5.3
Funcionalidade: Ver quantos estafetas estão previstos por hora

  Contexto:
    Dado que o estafeta "Tiago" indicou os tempos livres:
      | dia           | início | fim   |
      | segunda-feira | 11:30  | 14:00 |
    E que o estafeta "Estafeta 2" indicou os tempos livres:
      | dia           | início | fim   |
      | segunda-feira | 12:00  | 13:00 |

  @SCRUM-844
  Cenário: Conta os estafetas livres durante a hora inteira
    Quando a gestora "Marta" consulta os estafetas previstos por hora
    Então na segunda-feira às 11h estão previstos 0 estafetas
    E na segunda-feira às 12h estão previstos 2 estafetas
    E na segunda-feira às 13h estão previstos 1 estafetas

  @SCRUM-845
  Cenário: Uma hora com menos estafetas do que o mínimo fica em falta
    Quando a gestora "Marta" consulta os estafetas previstos por hora
    Então na segunda-feira às 12h não faltam estafetas
    E na segunda-feira às 13h faltam estafetas
