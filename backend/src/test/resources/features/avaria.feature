# language: pt
@SCRUM-55 @US7.2 @US7.12
Funcionalidade: Avarias reportadas pela telemetria e pelos estafetas

  @BR12 @SCRUM-103
  Cenário: Avaria reportada pela telemetria
    Dado que a e-bike "EB-07" está "disponível" com 80 % de bateria
    Quando o simulador envia um evento de avaria "battery" para a e-bike "EB-07"
    Então a e-bike "EB-07" fica "manutenção"
    E é aberto um ticket de manutenção "crítico" para a e-bike "EB-07"

  @BR12 @SCRUM-105
  Cenário: Avaria numa e-bike em uso só a tira de serviço na devolução
    Dado que o estafeta "Tiago" tem a e-bike "EB-07" em uso
    Quando o simulador envia um evento de avaria "brakes" para a e-bike "EB-07"
    Então a e-bike "EB-07" fica "em uso"
    Quando o estafeta "Tiago" devolve a e-bike na estação "Biblioteca"
    Então a e-bike "EB-07" fica "manutenção"

  @SCRUM-106
  Cenário: E-bike reservada que vai para manutenção perde a reserva
    Dado que o estafeta "Tiago" reservou a e-bike "EB-07"
    Quando o simulador envia um evento de avaria "battery" para a e-bike "EB-07"
    Então a reserva é cancelada pela manutenção
    E o estafeta "Tiago" consegue reservar a e-bike "EB-08"

  @SCRUM-104
  Cenário: Avaria nos primeiros minutos cancela o uso sem custos
    Dado que o estafeta "Tiago" tem a e-bike "EB-07" em uso
    Quando passam 4 minutos sem que o uso comece
    E o estafeta "Tiago" reporta a avaria "pedal partido"
    Então o uso é cancelado sem overtime e com o depósito devolvido
    E a e-bike "EB-07" fica "manutenção"
    E o estafeta "Tiago" consegue reservar a e-bike "EB-08"
