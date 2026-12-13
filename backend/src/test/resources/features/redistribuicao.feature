# language: pt
@SCRUM-1130 @US7.13
Funcionalidade: Registar a redistribuição de e-bikes entre estações

  Contexto:
    Dado que "sofia@ua.test" entrou na aplicação

  @SCRUM-1138
  Cenário: A coordenadora leva uma e-bike para outra estação
    Quando move a e-bike "EB-07" para a estação "Biblioteca"
    Então o pedido é aceite com o estado 201
    E a e-bike "EB-07" está na estação "Biblioteca" e continua "disponível"
    E o registo de redistribuições mostra a e-bike "EB-07" da "Cantina do Crasto" para a "Biblioteca"

  @BR3 @SCRUM-1136
  Esquema do Cenário: Só se leva uma e-bike para uma estação com lugares livres
    Dado que a estação "Biblioteca" tem <ocupadas> de 10 posições ocupadas
    E que "sofia@ua.test" entrou na aplicação
    Quando move para a estação "Biblioteca" uma e-bike disponível de outra estação
    Então o pedido <resultado> com o estado <estado>

    Exemplos:
      | ocupadas | resultado  | estado |
      | 9        | é aceite   | 201    |
      | 10       | é recusado | 409    |

  @SCRUM-1137
  Cenário: Uma e-bike em uso não se redistribui
    Dado que o estafeta "Tiago" tem a e-bike "EB-07" em uso
    E que "sofia@ua.test" entrou na aplicação
    Quando move a e-bike "EB-07" para a estação "Biblioteca"
    Então o pedido é recusado com o estado 409
    E a e-bike "EB-07" fica "em uso"

  @SCRUM-1139
  Cenário: Só a coordenadora de operações redistribui e-bikes
    Dado que "marta@ua.test" entrou na aplicação
    Quando move a e-bike "EB-07" para a estação "Biblioteca"
    Então o pedido é recusado com o estado 403
