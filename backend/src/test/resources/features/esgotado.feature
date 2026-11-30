# language: pt
@SCRUM-32 @US2.2
Funcionalidade: Marcar um prato como esgotado

  Cenário: O staff do ponto de venda marca um prato como esgotado
    Dado que "fernanda@ua.test" entrou na aplicação
    Quando marca o produto "Prato de peixe" da "Cantina do Crasto" como esgotado
    Então o produto "Prato de peixe" da "Cantina do Crasto" fica indisponível para encomenda

  Cenário: O staff de outro ponto de venda não pode
    Dado que "staff5@ua.test" entrou na aplicação
    Quando marca o produto "Prato de peixe" da "Cantina do Crasto" como esgotado
    Então o pedido é recusado com o estado 403
