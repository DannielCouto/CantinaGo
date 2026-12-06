# language: pt
@SCRUM-52 @US8.2
Funcionalidade: Indicações até à entrada do edifício

  @SCRUM-1001
  Cenário: Uma entrega no campus leva à porta do edifício
    Dado que o estafeta "Tiago" recolheu o pedido "P-101" do cliente "Inês"
    Quando o estafeta "Tiago" consulta as suas entregas
    Então a entrega do pedido "P-101" leva à entrada do "Edifício 4 — DETI": "Porta principal, junto ao parque de bicicletas"

  @SCRUM-1002
  Cenário: Uma entrega numa morada leva à própria morada
    Dado que o estafeta "Tiago" recolheu o pedido "P-102" para uma morada
    Quando o estafeta "Tiago" consulta as suas entregas
    Então a entrega do pedido "P-102" leva à morada, sem nota de entrada
