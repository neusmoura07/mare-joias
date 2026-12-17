# language: pt
Funcionalidade: Cotação de frete por cidade atendida

  Como visitante da loja
  Quero saber se a minha cidade é atendida e quanto custa o frete
  Para decidir a compra com clareza

  Cenário: CEP de Maceió é atendido com frete de R$ 7,00
    Dado que a cidade "Maceió" do estado "AL" está cadastrada com frete de 700 centavos
    Quando um visitante cotar o frete para o CEP "57000-000"
    Então a API de frete deve retornar o status HTTP 200
    E a cotação deve indicar entrega disponível com o frete de 700 centavos para a cidade "Maceió" e estado "AL"

  Cenário: CEP de cidade não atendida retorna indisponibilidade
    Dado que a cidade "Maceió" do estado "AL" está cadastrada com frete de 700 centavos
    Quando um visitante cotar o frete para o CEP "01000-000"
    Então a API de frete deve retornar o status HTTP 200
    E a cotação deve indicar entrega indisponível para a cidade "São Paulo" e estado "SP"

  Cenário: CEP inválido retorna mensagem amigável
    Quando um visitante cotar o frete para o CEP "123"
    Então a API de frete deve retornar o status HTTP 200
    E a cotação deve indicar a mensagem "CEP inválido. Informe os 8 dígitos."

  Cenário: Administrador lista as cidades atendidas
    Dado que a cidade "Maceió" do estado "AL" está cadastrada com frete de 700 centavos
    E que estou autenticado no painel de frete como administrador
    Quando eu listar as cidades atendidas como administrador
    Então a API de frete deve retornar o status HTTP 200
    E a lista deve conter a cidade "Maceió" com frete de 700 centavos

  Cenário: Cliente comum não acede ao painel de frete
    Dado que estou autenticado no painel de frete como cliente comum
    Quando eu tentar listar as cidades atendidas como cliente comum
    Então a API de frete deve retornar o status HTTP 403

  Cenário: Administrador cadastra uma nova cidade atendida
    Dado que a cidade "Maceió" do estado "AL" está cadastrada com frete de 700 centavos
    E que estou autenticado no painel de frete como administrador
    Quando eu cadastrar a cidade "Arapiraca" do estado "AL" com frete de 900 centavos
    Então a API de frete deve retornar o status HTTP 201
    E a cidade "Arapiraca" deve estar disponível na base de dados

  Cenário: Visitante consulta a configuração pública de frete grátis
    Quando um visitante consultar a configuração de frete grátis
    Então a API de frete deve retornar o status HTTP 200
    E a configuração de frete grátis deve estar ativa com valor mínimo de 19999 centavos

  Cenário: Administrador atualiza a configuração de frete grátis
    Dado que estou autenticado no painel de frete como administrador
    Quando eu atualizar a configuração de frete grátis para ativa com valor mínimo de 14999 centavos como administrador
    Então a API de frete deve retornar o status HTTP 200
    E a configuração de frete grátis deve estar ativa com valor mínimo de 14999 centavos

  Cenário: Cliente comum não pode alterar a configuração de frete grátis
    Dado que estou autenticado no painel de frete como cliente comum
    Quando eu tentar atualizar a configuração de frete grátis para ativa com valor mínimo de 1000 centavos como cliente comum
    Então a API de frete deve retornar o status HTTP 403
