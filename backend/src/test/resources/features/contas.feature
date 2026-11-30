# language: pt
@SCRUM-28 @US1.1 @US1.4 @US1.5
Funcionalidade: Contas, autenticação e papéis

  Cenário: Entrar com a conta da universidade
    Quando "tiago@ua.test" entra com a palavra-passe certa
    Então recebe um token com o papel "COURIER"

  Cenário: Palavra-passe errada é recusada
    Quando "tiago@ua.test" entra com a palavra-passe "errada"
    Então o pedido é recusado com o estado 401

  Cenário: Pedido sem autenticação
    Quando um pedido sem autenticação consulta o seu perfil
    Então o pedido é recusado com o estado 401

  Cenário: Cada papel só acede às suas funcionalidades
    Dado que "tiago@ua.test" entrou na aplicação
    Quando consulta a lista de utilizadores
    Então o pedido é recusado com o estado 403

  Cenário: O administrador atribui papéis
    Dado que "admin@ua.test" entrou na aplicação
    Quando atribui ao utilizador "fernanda@ua.test" os papéis "STAFF, CUSTOMER"
    Então o utilizador "fernanda@ua.test" tem os papéis "STAFF, CUSTOMER"
