# language: pt
@SCRUM-54 @US7.5
Funcionalidade: Devolver a e-bike numa estação

  Contexto:
    Dado que o estafeta "Tiago" tem a e-bike "EB-07" em uso

  @BR3 @SCRUM-119
  Esquema do Cenário: Devolver depende da capacidade da estação
    Dado que a estação "Biblioteca" tem <ocupadas> de 10 posições ocupadas
    Quando o estafeta "Tiago" devolve a e-bike na estação "Biblioteca"
    Então a devolução é <resultado>

    Exemplos:
      | ocupadas | resultado |
      | 9        | aceite    |
      | 10       | recusada  |

  @SCRUM-120
  Cenário: A e-bike devolvida fica disponível na estação
    Quando o estafeta "Tiago" devolve a e-bike na estação "Biblioteca"
    Então a e-bike "EB-07" fica "disponível"
    E a e-bike "EB-07" aparece nas e-bikes reserváveis da estação
