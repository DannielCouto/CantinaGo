# language: pt
@SCRUM-64 @US11.2
Funcionalidade: Ver os pratos mais pedidos

  Contexto:
    Dado que são 11:00 de terça-feira
    E que a "Cantina do Crasto" teve estes pedidos:
      | prato       | quantidade | entrega há     | estado    |
      | Francesinha | 2          | 1 dia          | entregue  |
      | Sopa do dia | 1          | 1 dia          | entregue  |
      | Sopa do dia | 1          | 3 dias         | entregue  |
      | Sopa do dia | 1          | 7 dias         | entregue  |
      | Francesinha | 5          | 2 dias         | cancelado |
      | Francesinha | 4          | 7 dias e 1 min | entregue  |

  @SCRUM-991
  Cenário: A última semana conta só os pedidos pagos dos últimos 7 dias
    Quando "fernanda@ua.test" consulta os pratos mais pedidos dos últimos 7 dias
    Então vê os pratos:
      | prato       | quantidade | pedidos |
      | Sopa do dia | 3          | 3       |
      | Francesinha | 2          | 1       |

  @SCRUM-990
  Cenário: O último mês inclui os pedidos mais antigos
    Quando "fernanda@ua.test" consulta os pratos mais pedidos dos últimos 30 dias
    Então vê os pratos:
      | prato       | quantidade | pedidos |
      | Francesinha | 6          | 2       |
      | Sopa do dia | 3          | 3       |

  @SCRUM-989
  Cenário: O staff de outro ponto de venda não vê os pratos
    Quando "staff3@ua.test" consulta os pratos mais pedidos dos últimos 7 dias
    Então a consulta dos pratos é recusada com o estado 403
