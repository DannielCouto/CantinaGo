# language: pt
@SCRUM-32 @US2.2
Funcionalidade: Marcar um prato como esgotado

  Contexto:
    Dado que são 11:00 de terça-feira

  Cenário: O staff do ponto de venda marca um prato como esgotado
    Dado que "fernanda@ua.test" entrou na aplicação
    Quando marca o produto "Prato de peixe" da "Cantina do Crasto" como esgotado
    Então o produto "Prato de peixe" da "Cantina do Crasto" fica indisponível para encomenda

  Cenário: Um pedido pago com um prato que esgotou fica assinalado
    Dado que a cliente "Inês" pagou "Prato de carne" da "Cantina do Crasto" para as 13:00
    E que "fernanda@ua.test" entrou na aplicação
    Quando consulta a fila da "Cantina do Crasto"
    Então o pedido de "Inês" não está assinalado
    Quando marca o produto "Prato de carne" da "Cantina do Crasto" como esgotado
    E consulta a fila da "Cantina do Crasto"
    Então o pedido de "Inês" está assinalado com "Prato de carne" esgotado

  Cenário: O staff de outro ponto de venda não pode
    Dado que "staff5@ua.test" entrou na aplicação
    Quando marca o produto "Prato de peixe" da "Cantina do Crasto" como esgotado
    Então o pedido é recusado com o estado 403
