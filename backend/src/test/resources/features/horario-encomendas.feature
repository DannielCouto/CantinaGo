# language: pt
@SCRUM-33 @US2.3
Funcionalidade: Definir o horário de encomendas

  Contexto:
    Dado que são 11:00 de terça-feira
    E a "Cantina do Crasto" serve das 11:30 às 14:30

  @BR16 @SCRUM-999
  Esquema do Cenário: Só se aceitam entregas dentro do horário de encomendas
    Dado que "fernanda@ua.test" entrou na aplicação
    E a "Cantina do Crasto" aceita encomendas das 12:00 às 13:30
    E que a cliente "Inês" entrou na aplicação
    Quando a cliente "Inês" pede entrega para terça-feira <hora>
    Então o pedido é <resultado>

    Exemplos:
      | hora  | resultado |
      | 11:59 | recusado  |
      | 12:00 | aceite    |
      | 13:30 | aceite    |
      | 13:31 | recusado  |

  @BR16 @SCRUM-998
  Cenário: O horário de encomendas fica dentro do horário de funcionamento
    Dado que "fernanda@ua.test" entrou na aplicação
    Quando a "Cantina do Crasto" aceita encomendas das 14:00 às 15:00
    Então o pedido é recusado com o estado 400

  @SCRUM-997
  Cenário: Só o staff do ponto de venda muda o horário de encomendas
    Dado que "staff3@ua.test" entrou na aplicação
    Quando a "Cantina do Crasto" aceita encomendas das 12:00 às 13:30
    Então o pedido é recusado com o estado 403
