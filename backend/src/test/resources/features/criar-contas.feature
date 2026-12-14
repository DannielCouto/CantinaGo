# language: pt
@SCRUM-1133
Funcionalidade: O gestor cria contas para os papéis operacionais

  @SCRUM-1149
  Esquema do Cenário: O gestor cria contas para os papéis operacionais
    Dado que "marta@ua.test" entrou na aplicação
    Quando cria a conta "nova@ua.test" com os papéis "<papeis>"
    Então a conta é criada com os papéis "<papeis>"
    E "nova@ua.test" consegue entrar com a palavra-passe definida

    Exemplos:
      | papeis                               |
      | STAFF                                |
      | OPERATOR                             |
      | TECHNICIAN                           |
      | COURIER                              |
      | STAFF, OPERATOR, TECHNICIAN, COURIER |

  @SCRUM-1153
  Esquema do Cenário: O gestor não pode atribuir papéis de gestão
    Dado que "marta@ua.test" entrou na aplicação
    Quando cria a conta "nova@ua.test" com os papéis "<papeis>"
    Então o pedido é recusado com o estado 403
    E a conta "nova@ua.test" não existe

    Exemplos:
      | papeis         |
      | MANAGER        |
      | ADMIN          |
      | STAFF, MANAGER |

  @SCRUM-1152
  Cenário: Um email já registado é recusado
    Dado que "marta@ua.test" entrou na aplicação
    Quando cria a conta "FERNANDA@ua.test" com os papéis "STAFF"
    Então o pedido é recusado com o estado 409

  @SCRUM-1148
  Cenário: Uma palavra-passe com menos de 8 caracteres é recusada
    Dado que "marta@ua.test" entrou na aplicação
    Quando cria a conta "nova@ua.test" com a palavra-passe "1234567"
    Então o pedido é recusado com o estado 400
    E a conta "nova@ua.test" não existe

  @SCRUM-1151
  Cenário: Quem não é gestor nem administrador não cria contas
    Dado que "sofia@ua.test" entrou na aplicação
    Quando cria a conta "nova@ua.test" com os papéis "STAFF"
    Então o pedido é recusado com o estado 403
    E a conta "nova@ua.test" não existe

  @SCRUM-1147
  Cenário: O administrador continua a criar contas com qualquer papel
    Dado que "admin@ua.test" entrou na aplicação
    Quando cria a conta "nova@ua.test" com os papéis "MANAGER"
    Então a conta é criada com os papéis "MANAGER"

  @SCRUM-1150
  Cenário: O gestor vê as contas que criou
    Dado que "marta@ua.test" entrou na aplicação
    E criou a conta "nova@ua.test" com os papéis "TECHNICIAN"
    Quando consulta as contas que criou
    Então a lista tem a conta "nova@ua.test"
    E a lista não tem a conta "fernanda@ua.test"
