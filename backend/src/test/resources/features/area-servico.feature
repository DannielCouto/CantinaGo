# language: pt
@SCRUM-53 @US8.3
Funcionalidade: Definir a área de serviço no mapa

  Contexto:
    Dado que são 11:00 de terça-feira
    E que a gestora "Marta" definiu a área de serviço com centro no "Edifício 4 — DETI" e raio de 1.0 km
    E que a cliente "Inês" entrou na aplicação
    E que a cliente "Inês" tem no carrinho um prato da "Cantina de Santiago"

  @BR10 @SCRUM-1004
  Esquema do Cenário: Só são aceites moradas dentro da nova área
    Quando indica uma morada a <distancia> km a <direcao> do "Edifício 4 — DETI"
    Então o pedido é <resultado>

    Exemplos:
      | distancia | direcao | resultado |
      | 1.0       | norte   | aceite    |
      | 1.1       | norte   | recusado  |
      | 1.5       | sul     | recusado  |

  @SCRUM-1003
  Cenário: Só a gestora define a área de serviço
    Quando "sofia@ua.test" tenta definir a área de serviço com centro no "Edifício 1 — Reitoria" e raio de 5.0 km
    Então a alteração da área é recusada com o estado 403
    E a área de serviço continua com centro no "Edifício 4 — DETI" e raio de 1.0 km
