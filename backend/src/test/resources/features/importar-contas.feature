# language: pt
@SCRUM-1133
Funcionalidade: O administrador cria contas em massa a partir de um ficheiro CSV

  @SCRUM-1146
  Cenário: O administrador importa as contas de um ficheiro CSV
    Dado que "admin@ua.test" entrou na aplicação
    Quando carrega o ficheiro de contas
      """
      name,email,password,roles
      Rita Nunes,rita.nunes@ua.test,pw-rita-001,TECHNICIAN
      Carlos Dias,carlos.dias@ua.test,pw-carlos-01,STAFF|COURIER
      Nova Gestora,gestora2@ua.test,pw-gestora-1,MANAGER
      """
    Então são criadas 3 contas
    E "carlos.dias@ua.test" tem os papéis "STAFF, COURIER"
    E "rita.nunes@ua.test" consegue entrar com a palavra-passe "pw-rita-001"

  @SCRUM-1144
  Cenário: Um ficheiro com erros não cria nenhuma conta
    Dado que "admin@ua.test" entrou na aplicação
    Quando carrega o ficheiro de contas
      """
      name,email,password,roles
      Rita Nunes,rita.nunes@ua.test,pw-rita-001,TECHNICIAN
      Carlos Dias,carlos.dias@ua.test,curta,STAFF
      Fernanda Sousa,fernanda@ua.test,pw-fernanda1,STAFF
      """
    Então o pedido é recusado com o estado 400
    E a importação indica o erro "PASSWORD_TOO_SHORT" na linha 3
    E a importação indica o erro "EMAIL_TAKEN" na linha 4
    E a conta "rita.nunes@ua.test" não existe

  @SCRUM-1145
  Cenário: O gestor não pode importar contas em massa
    Dado que "marta@ua.test" entrou na aplicação
    Quando carrega o ficheiro de contas
      """
      name,email,password,roles
      Rita Nunes,rita.nunes@ua.test,pw-rita-001,TECHNICIAN
      """
    Então o pedido é recusado com o estado 403
    E a conta "rita.nunes@ua.test" não existe
