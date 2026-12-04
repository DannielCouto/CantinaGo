# language: pt
@SCRUM-35 @US3.2
Funcionalidade: Agendar a hora de entrega

  Contexto:
    Dado que são 11:00 de terça-feira
    E a "Cantina do Crasto" serve das 11:30 às 14:30
    E que a cliente "Inês" entrou na aplicação

  @BR15 @BR16 @SCRUM-117
  Esquema do Cenário: Validar a hora de entrega
    Quando a cliente "Inês" pede entrega para <quando>
    Então o pedido é <resultado>

    Exemplos:
      | quando             | resultado |
      | terça-feira 11:29  | recusado  |
      | terça-feira 11:30  | aceite    |
      | terça-feira 14:30  | aceite    |
      | terça-feira 14:31  | recusado  |
      | quarta-feira 12:00 | aceite    |
      | quinta-feira 12:00 | recusado  |
