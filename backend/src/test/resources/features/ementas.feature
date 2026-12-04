# language: pt
@SCRUM-31 @US2.1
Funcionalidade: Ver as ementas do dia dos pontos de venda

  Contexto:
    Dado que são 11:00 de terça-feira

  @SCRUM-147
  Cenário: A cliente vê a ementa com preços e descrições
    Quando a cliente consulta a ementa da "Cantina do Crasto"
    Então o produto "Francesinha" custa 4.50 € e está disponível

  @SCRUM-148
  Cenário: Um prato esgotado aparece como indisponível
    Dado que o produto "Prato de peixe" da "Cantina do Crasto" está esgotado
    Quando a cliente consulta a ementa da "Cantina do Crasto"
    Então o produto "Prato de peixe" aparece como indisponível

  @SCRUM-543
  Esquema do Cenário: A ementa muda com o dia
    Quando a cliente consulta a ementa da "Cantina do Crasto" de <dia>
    Então a ementa tem "<tem>" e não tem "<não tem>"

    Exemplos:
      | dia          | tem                | não tem            |
      | terça-feira  | Francesinha        | Bacalhau com natas |
      | quarta-feira | Bacalhau com natas | Francesinha        |

  @SCRUM-542
  Cenário: Depois do serviço já não há ementa do dia
    Dado que são 21:01 de terça-feira
    Quando a cliente consulta a ementa da "Cantina do Crasto"
    Então a ementa tem 0 produtos
