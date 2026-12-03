# language: pt
Funcionalidade: Autenticação e Registo de Utilizadores
  Como um cliente da MareJoias
  Quero poder registar-me e iniciar sessão
  Para obter um token de acesso às rotas protegidas

  Cenário: Registo de um novo utilizador com sucesso
    Dado que eu tenho os seguintes dados de registo:
      | name  | email             | password | cpf         |
      | Nuno  | nuno@teste.com    | 123456   | 11122233344 |
    Quando eu envio um pedido POST para "/api/v1/auth/register" com esses dados
    Então a resposta deve ter o status 201

  Cenário: Falha ao registar utilizador com email duplicado
    Dado que já existe um utilizador com o email "nuno@teste.com" na base de dados
    E que eu tenho os seguintes dados de registo:
      | name  | email             | password | cpf         |
      | Nuno2 | nuno@teste.com    | 654321   | 99988877766 |
    Quando eu envio um pedido POST para "/api/v1/auth/register" com esses dados
    Então a resposta deve ter o status 400

  Cenário: Login com sucesso e geração de Token JWT
    Dado que já existe um utilizador com o email "login@teste.com" e senha "senha123" na base de dados
    Quando eu envio um pedido POST para "/api/v1/auth/login" com o email "login@teste.com" e senha "senha123"
    Então a resposta deve ter o status 200
    E o corpo da resposta deve conter o campo "token" preenchido

  Cenário: Login com credenciais inválidas é rejeitado
    Dado que já existe um utilizador com o email "login@teste.com" e senha "senha123" na base de dados
    Quando eu envio um pedido POST para "/api/v1/auth/login" com o email "login@teste.com" e senha "senha-errada"
    Então a resposta deve ter o status 403

  Cenário: CPF é persistido cifrado com blind index após o registo
    Dado que eu tenho os seguintes dados de registo:
      | name | email           | password | cpf            |
      | Ana  | ana@teste.com   | 123456   | 123.456.789-00 |
    Quando eu envio um pedido POST para "/api/v1/auth/register" com esses dados
    Então a resposta deve ter o status 201
    E o CPF do utilizador "ana@teste.com" deve estar cifrado com prefixo "v1:" e blind index preenchido

  Cenário: Falha ao registar utilizador com CPF duplicado mesmo com formatação distinta
    Dado que eu tenho os seguintes dados de registo:
      | name | email          | password | cpf            |
      | Ana  | ana@teste.com  | 123456   | 123.456.789-00 |
    Quando eu envio um pedido POST para "/api/v1/auth/register" com esses dados
    Então a resposta deve ter o status 201
    E que eu tenho os seguintes dados de registo:
      | name | email            | password | cpf         |
      | Bia  | bia@teste.com    | 654321   | 12345678900 |
    Quando eu envio um pedido POST para "/api/v1/auth/register" com esses dados
    Então a resposta deve ter o status 400
