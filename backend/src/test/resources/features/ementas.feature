# language: pt
@SCRUM-31 @US2.1
Funcionalidade: Ver as ementas dos pontos de venda

  Cenário: A cliente vê a ementa com preços e descrições
    Quando a cliente consulta a ementa da "Cantina do Crasto"
    Então a ementa tem 12 produtos
    E o produto "Francesinha" custa 4.50 € e está disponível

  Cenário: Um prato esgotado aparece como indisponível
    Dado que o produto "Prato de peixe" da "Cantina do Crasto" está esgotado
    Quando a cliente consulta a ementa da "Cantina do Crasto"
    Então o produto "Prato de peixe" aparece como indisponível
