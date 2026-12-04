# language: pt
@SCRUM-54 @US7.14
Funcionalidade: Regras de uso definidas pela gestora do serviço

  @BR1 @SCRUM-155
  Cenário: Nova bateria mínima aplica-se logo às e-bikes reserváveis
    Dado que a e-bike "EB-09" está "disponível" com 22 % de bateria
    E que "marta@ua.test" entrou na aplicação
    Quando define a bateria mínima para 25 %
    Então a e-bike "EB-09" não aparece nas e-bikes reserváveis da estação

  @SCRUM-156
  Cenário: Só a gestora do serviço altera as regras
    Dado que "sofia@ua.test" entrou na aplicação
    Quando define a bateria mínima para 25 %
    Então o pedido é recusado com o estado 403

  @BR2 @SCRUM-158
  Cenário: Nova duração máxima não afeta usos a decorrer
    Dado que a duração máxima de uso é 120 minutos
    E que o estafeta "Tiago" tem a e-bike "EB-07" em uso
    E que "marta@ua.test" entrou na aplicação
    Quando define a duração máxima para 150 minutos
    Então o uso do estafeta "Tiago" mantém o limite de 120 minutos
    E os usos iniciados a seguir têm o limite de 150 minutos

  @BR3 @SCRUM-157
  Cenário: Capacidade abaixo da ocupação atual
    Dado que o estafeta "Tiago" tem a e-bike "EB-07" em uso
    E que a estação "Residências de Santiago" tem 8 e-bikes
    E que "marta@ua.test" entrou na aplicação
    Quando define a capacidade da estação "Residências de Santiago" para 6
    Então a estação "Residências de Santiago" tem capacidade para 6 e-bikes
    E a estação "Residências de Santiago" deixa de aceitar devoluções até ter menos de 6 e-bikes
