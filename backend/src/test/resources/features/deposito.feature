# language: pt
@SCRUM-54 @US7.6
Funcionalidade: Depósito e overtime

  @BR4 @SCRUM-154
  Cenário: Depósito devolvido no fim do uso
    Dado que o estafeta "Tiago" tem a e-bike "EB-07" em uso
    E foi cobrado um depósito de 10 € no gateway de pagamento
    Quando o estafeta "Tiago" devolve a e-bike na estação "Biblioteca"
    Então o depósito de 10 € é devolvido

  @BR4 @SCRUM-152
  Cenário: Depósito recusado impede o desbloqueio
    Dado que o gateway de pagamento recusa as cobranças
    Quando o estafeta "Tiago" desbloqueia a e-bike "EB-07"
    Então o desbloqueio é recusado por falta de pagamento
    E a e-bike "EB-07" fica "disponível"

  @BR2 @BR5 @SCRUM-153
  Esquema do Cenário: Cálculo do overtime
    Dado que a duração máxima de uso é 120 minutos
    E que o estafeta "Tiago" tem a e-bike "EB-07" em uso
    Quando o estafeta "Tiago" devolve a e-bike ao fim de <minutos> minutos
    Então é cobrado um overtime de <valor> €

    Exemplos:
      | minutos | valor |
      | 120     | 0.00  |
      | 121     | 0.50  |
      | 135     | 0.50  |
      | 136     | 1.00  |
