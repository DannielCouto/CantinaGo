# language: pt
@SCRUM-54 @US7.1
Funcionalidade: Reservar e desbloquear uma e-bike

  Contexto:
    Dado que o estafeta "Tiago" está aprovado

  @BR1 @SCRUM-94
  Esquema do Cenário: Reserva depende do estado e da bateria
    Dado que a e-bike "EB-07" está "<estado>" com <bateria> % de bateria
    Quando o estafeta "Tiago" tenta reservar a e-bike "EB-07"
    Então a reserva é <resultado>

    Exemplos:
      | estado     | bateria | resultado |
      | disponível | 20      | aceite    |
      | disponível | 19      | recusada  |
      | reservada  | 90      | recusada  |
      | manutenção | 90      | recusada  |

  @BR6 @SCRUM-99
  Cenário: Reserva expira
    Dado que o estafeta "Tiago" reservou a e-bike "EB-07"
    Quando passam 15 minutos sem que o uso comece
    Então a reserva é cancelada
    E a e-bike "EB-07" fica "disponível"

  @BR6 @SCRUM-95
  Cenário: Desbloquear a e-bike reservada dentro do prazo
    Dado que o estafeta "Tiago" reservou a e-bike "EB-07"
    Quando passam 14 minutos sem que o uso comece
    E o estafeta "Tiago" desbloqueia a e-bike "EB-07"
    Então a e-bike "EB-07" fica "em uso"

  @BR7 @SCRUM-96
  Cenário: Só uma reserva ativa por estafeta
    Dado que o estafeta "Tiago" reservou a e-bike "EB-07"
    Quando o estafeta "Tiago" tenta reservar a e-bike "EB-08"
    Então a reserva é recusada

  @BR7 @SCRUM-97
  Cenário: Só um uso ativo por estafeta
    Dado que o estafeta "Tiago" tem a e-bike "EB-07" em uso
    Quando o estafeta "Tiago" desbloqueia a e-bike "EB-08"
    Então o desbloqueio é recusado

  @SCRUM-98
  Cenário: Uma e-bike reservada não pode ser desbloqueada por outro estafeta
    Dado que o estafeta "Tiago" reservou a e-bike "EB-07"
    Quando o estafeta "Estafeta 2" desbloqueia a e-bike "EB-07"
    Então o desbloqueio é recusado
