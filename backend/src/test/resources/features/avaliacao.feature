# language: pt
@SCRUM-60
Funcionalidade: Avaliar a entrega

  Contexto:
    Dado que são 11:00 de terça-feira
    E que a cliente "Inês" fez um pedido com entrega em "edifício 4, gabinete 4.2.15"
    E o estafeta "Tiago" aceitou o pedido
    E o estafeta "Tiago" confirma a entrega

  @SCRUM-740
  Cenário: A cliente avalia e o estafeta vê a avaliação
    Quando a cliente "Inês" dá 4 estrelas à entrega, com o comentário "Chegou quente"
    Então o estafeta "Tiago" vê 4 estrelas nessa entrega
    E a média de avaliações do estafeta "Tiago" inclui essa entrega

  @SCRUM-739
  Cenário: Uma entrega só se avalia uma vez
    Dado que a cliente "Inês" deu 4 estrelas à entrega
    Quando a cliente "Inês" dá 1 estrelas à entrega, com o comentário "Mudei de ideias"
    Então a avaliação é recusada com o estado 409
    E o estafeta "Tiago" vê 4 estrelas nessa entrega

  @SCRUM-738
  Esquema do Cenário: Só de 1 a 5 estrelas
    Quando a cliente "Inês" dá <estrelas> estrelas à entrega, com o comentário ""
    Então a avaliação é recusada com o estado 400

    Exemplos:
      | estrelas |
      | 0        |
      | 6        |
