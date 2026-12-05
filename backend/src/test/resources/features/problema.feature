# language: pt
@SCRUM-61
Funcionalidade: Reportar um problema com o pedido e pedir reembolso

  Contexto:
    Dado que são 11:00 de terça-feira
    E que a cliente "Inês" recebeu um pedido com "Francesinha" e "Sopa do dia"
    E a cliente "Inês" reporta que faltou a "Sopa do dia", com fotografia

  @SCRUM-742
  Cenário: A assistência aprova e a cliente recebe o valor do prato
    Quando a operadora "Sofia" aprova o reembolso
    Então a cliente "Inês" vê o problema "aprovado"
    E é reembolsado 0.80 € do pedido

  @SCRUM-744
  Cenário: A assistência recusa e explica porquê
    Quando a operadora "Sofia" recusa o reembolso porque "A sopa foi entregue"
    Então a cliente "Inês" vê o problema "recusado", com o motivo "A sopa foi entregue"
    E nada é reembolsado do pedido

  @SCRUM-743
  Cenário: A assistência vê a fotografia
    Então a operadora "Sofia" vê a fotografia do problema
