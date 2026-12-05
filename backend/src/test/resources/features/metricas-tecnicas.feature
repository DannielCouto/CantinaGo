# language: pt
@SCRUM-586 @US11.4
Funcionalidade: Métricas técnicas da plataforma

  @SCRUM-589
  Cenário: A gestora vê os pedidos à API com a latência
    Dado que "marta@ua.test" entrou na aplicação
    E que as métricas técnicas foram consultadas
    Quando as e-bikes de uma estação são consultadas 3 vezes
    E as métricas técnicas são consultadas
    Então a rota "GET /api/stations/{id}/ebikes" tem mais 3 pedidos, com p95 e alvo de 300 ms

  @SCRUM-587
  Cenário: O administrador vê as métricas técnicas
    Dado que "admin@ua.test" entrou na aplicação
    Quando as métricas técnicas são consultadas
    Então as métricas técnicas mostram desde quando contam

  @SCRUM-590
  Cenário: Só a gestora e o administrador veem as métricas técnicas
    Dado que "ines@ua.test" entrou na aplicação
    Quando as métricas técnicas são consultadas
    Então o pedido é recusado com o estado 403

  @SCRUM-588
  Cenário: O atraso de uma leitura de telemetria aparece nas métricas
    Dado que "marta@ua.test" entrou na aplicação
    E que as métricas técnicas foram consultadas
    Quando o simulador envia para a e-bike "EB-07" uma leitura feita há 2 segundos
    E as métricas técnicas são consultadas
    Então há mais 1 leitura de telemetria, com um atraso de 2 s
