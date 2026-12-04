# language: pt
@SCRUM-54 @US7.7 @US7.8
Funcionalidade: Registo e ciclo de vida da frota

  Contexto:
    Dado que "sofia@ua.test" entrou na aplicação

  @SCRUM-143
  Cenário: Registar uma e-bike numa estação com lugar
    Quando regista a e-bike "EB-90" do tipo "carga" na estação "Biblioteca"
    Então a e-bike "EB-90" fica "disponível"
    E a e-bike "EB-90" aparece nas e-bikes reserváveis da estação

  @BR3 @SCRUM-144
  Cenário: Uma estação cheia não recebe e-bikes novas
    Dado que a estação "Biblioteca" tem 10 de 10 posições ocupadas
    Quando regista a e-bike "EB-91" do tipo "normal" na estação "Biblioteca"
    Então o pedido é recusado com o estado 409

  @SCRUM-142
  Cenário: Desativar e voltar a ativar uma e-bike
    Quando desativa a e-bike "EB-07"
    Então a resposta mostra a e-bike "EB-07" em "manutenção" na sua estação
    E a e-bike "EB-07" fica "manutenção"
    Quando ativa a e-bike "EB-07"
    Então a resposta mostra a e-bike "EB-07" em "disponível" na sua estação
    E a e-bike "EB-07" fica "disponível"

  @SCRUM-141
  Cenário: Não é possível retirar uma e-bike em uso
    Dado que o estafeta "Tiago" tem a e-bike "EB-07" em uso
    E que "sofia@ua.test" entrou na aplicação
    Quando retira a e-bike "EB-07"
    Então o pedido é recusado com o estado 409
    E a e-bike "EB-07" fica "em uso"

  @SCRUM-145
  Cenário: Uma e-bike reservada que é retirada perde a reserva
    Dado que o estafeta "Tiago" reservou a e-bike "EB-07"
    E que "sofia@ua.test" entrou na aplicação
    Quando retira a e-bike "EB-07"
    Então o pedido é aceite com o estado 200
    E a e-bike "EB-07" fica "retirada"
    E a reserva é cancelada pela manutenção
