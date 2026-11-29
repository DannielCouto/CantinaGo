# language: pt
@SCRUM-54 @US7.14
Funcionalidade: Regras de uso definidas pela gestora do serviço

  @BR1
  Cenário: Nova bateria mínima aplica-se logo às e-bikes reserváveis
    Dado que a e-bike "EB-09" está "disponível" com 22 % de bateria
    E que "marta@ua.test" entrou na aplicação
    Quando define a bateria mínima para 25 %
    Então a e-bike "EB-09" não aparece nas e-bikes reserváveis da estação

  Cenário: Só a gestora do serviço altera as regras
    Dado que "sofia@ua.test" entrou na aplicação
    Quando define a bateria mínima para 25 %
    Então o pedido é recusado com o estado 403

  @BR3
  Cenário: Capacidade abaixo da ocupação atual é aceite
    Dado que "marta@ua.test" entrou na aplicação
    Quando define a capacidade da estação "Residências de Santiago" para 6
    Então a estação "Residências de Santiago" tem capacidade para 6 e-bikes
