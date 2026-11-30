# language: pt
@SCRUM-40 @US3.7
Funcionalidade: Confirmar a entrega com o código do cliente

  Contexto:
    Dado que o estafeta "Tiago" recolheu o pedido "P-101" do cliente "Rui"
    E o código de entrega do pedido "P-101" é "4821"

  Cenário: Código certo confirma a entrega
    Quando o estafeta "Tiago" introduz o código "4821"
    Então o pedido "P-101" fica "entregue"

  Cenário: Código errado não confirma a entrega
    Quando o estafeta "Tiago" introduz o código "1111"
    Então o pedido "P-101" fica "recolhido"
