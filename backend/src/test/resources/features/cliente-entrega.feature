# language: pt
@SCRUM-583
Funcionalidade: Ver o nome do cliente na entrega

  @SCRUM-584
  Cenário: O estafeta vê o nome de quem fez o pedido
    Dado que o estafeta "Tiago" recolheu o pedido "P-101" do cliente "Rui"
    Quando o estafeta "Tiago" consulta as suas entregas
    Então a entrega do pedido "P-101" mostra o cliente "Rui Matos"
    E não mostra o email nem o código de entrega do cliente
