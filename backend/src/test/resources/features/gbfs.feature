# language: pt
@SCRUM-1131 @US8.4
Funcionalidade: Feed GBFS v3.0 das estações e e-bikes

  @SCRUM-1142
  Cenário: Uma aplicação externa descobre os ficheiros do feed sem autenticação
    Quando uma aplicação externa lê o ficheiro "gbfs.json"
    Então recebe um documento GBFS da versão "3.0"
    E o documento lista os ficheiros "system_information, vehicle_types, station_information, station_status"

  @BR1 @SCRUM-1143
  Esquema do Cenário: Só conta como disponível uma e-bike que se pode alugar
    Dado que a e-bike "EB-07" está "disponível" com <bateria> % de bateria
    Quando uma aplicação externa lê o ficheiro "station_status.json"
    Então a "Cantina do Crasto" mostra as e-bikes alugáveis, <conta> a "EB-07"

    Exemplos:
      | bateria | conta         |
      | 20      | contando com  |
      | 19      | sem contar    |

  @BR3 @SCRUM-1141
  Cenário: Uma estação cheia não recebe devoluções
    Dado que a estação "Biblioteca" tem 10 de 10 posições ocupadas
    Quando uma aplicação externa lê o ficheiro "station_status.json"
    Então a "Biblioteca" aparece com 0 lugares livres e sem aceitar devoluções
