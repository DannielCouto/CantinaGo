# language: pt
@SCRUM-55 @US7.10 @US7.11
Funcionalidade: Manutenção com SLA

  @BR9 @SCRUM-160
  Esquema do Cenário: Prazo de SLA conforme a gravidade
    Quando a operadora abre um ticket "<gravidade>" às 10:00 para a e-bike "EB-07"
    Então o prazo do ticket é <prazo>
    E a e-bike "EB-07" fica "manutenção"

    Exemplos:
      | gravidade | prazo                 |
      | normal    | 10:00 do dia seguinte |
      | crítico   | 14:00                 |

  @SCRUM-161
  Cenário: Fechar ticket devolve a e-bike ao serviço
    Dado que a e-bike "EB-07" está em "manutenção" com um ticket atribuído ao técnico "João"
    Quando o técnico "João" fecha o ticket com a intervenção "troca de bateria"
    Então a e-bike "EB-07" fica "disponível"
    E o tempo de reparação é registado

  @SCRUM-159
  Cenário: Só o técnico atribuído fecha o ticket
    Dado que a e-bike "EB-07" está em "manutenção" com um ticket atribuído ao técnico "João"
    Quando o técnico "Técnico 2" fecha o ticket com a intervenção "troca de bateria"
    Então o pedido é recusado com o estado 403
    E a e-bike "EB-07" fica "manutenção"
