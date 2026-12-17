# language: pt
Funcionalidade: Gestão de Catálogo e Montra de Produtos
  Como um cliente ou administrador do e-commerce
  Quero interagir com a montra de produtos e gerir o inventário
  Para que os clientes possam navegar e a administração possa controlar o stock

  Cenário: Listagem de produtos ativos na montra pública
    Dado que existem produtos cadastrados e ativos no sistema
    Quando um utilizador aceder à listagem de produtos da montra
    Então o sistema deve retornar os produtos com status HTTP 200 OK
    E apenas os produtos com o estado ativo devem ser exibidos

  Cenário: Filtrar produtos por categoria com sucesso
    Dado que existe uma categoria cadastrada com o slug "anel-de-ouro" contendo produtos ativos
    Quando um cliente filtrar os produtos utilizando o slug "anel-de-ouro"
    Então o sistema deve retornar apenas os produtos pertencentes a essa categoria
    E retornar o status HTTP 200 OK

  Cenário: Bloqueio de cadastro de produto por utilizador sem permissão de Administrador
    Dado que estou autenticado como um cliente comum CUSTOMER
    Quando tentar enviar uma requisição POST para criar um novo produto no catálogo
    Então o sistema deve recusar a operação
    E retornar o status HTTP 403 Forbidden

  Cenário: Administrador cria um produto e recebe o contrato ProductSummaryDTO
    Dado que estou autenticado na API como administrador do catálogo
    E existe uma categoria cadastrada com nome "Anéis" e slug "aneis-t11"
    Quando eu criar um produto via POST com nome "Anel T11", slug "anel-t11" e sku "SKU-T11"
    Então o sistema deve retornar o status HTTP 201 Created
    E a resposta do produto criado deve conter os campos resumidos
    E a resposta do produto criado não deve expor o objeto "category" aninhado

  Cenário: Listagem pública de apenas categorias ativas
    Dado que existe uma categoria ativa com nome "Anéis" e slug "aneis-publico"
    Dado que existe uma categoria inativa com nome "Colares" e slug "colares-inativo"
    Quando um visitante aceder à listagem pública de categorias
    Então retornar o status HTTP 200 OK
    E a lista de categorias deve conter apenas a categoria "Anéis"

  Cenário: Administrador lista todas as categorias, incluindo as inativas
    Dado que estou autenticado na API como administrador do catálogo
    Dado que existe uma categoria ativa com nome "Anéis" e slug "aneis-admin"
    Dado que existe uma categoria inativa com nome "Colares" e slug "colares-admin"
    Quando eu listar todas as categorias como administrador
    Então retornar o status HTTP 200 OK
    E a lista de categorias deve conter a categoria inativa "Colares"

  Cenário: Administrador desativa e reativa uma categoria
    Dado que estou autenticado na API como administrador do catálogo
    Dado que existe uma categoria ativa com nome "Brincos" e slug "brincos-admin"
    Quando eu desativar a categoria criada
    Então retornar o status HTTP 204 No Content
    E a categoria criada deve estar inativa
    Quando eu reativar a categoria criada
    Então retornar o status HTTP 204 No Content
    E a categoria criada deve estar ativa

  Cenário: Bloqueio de desativação de categoria por cliente comum
    Dado que estou autenticado como um cliente comum CUSTOMER
    Dado que existe uma categoria ativa com nome "Pulseiras" e slug "pulseiras-idor"
    Quando eu tentar desativar a categoria criada
    Então o sistema deve recusar a operação
    E retornar o status HTTP 403 Forbidden

  Cenário: Administrador cadastra variação com cor e verifica a cor no detalhe do produto
    Dado que estou autenticado na API como administrador do catálogo
    E existe uma categoria cadastrada com nome "Anéis" e slug "aneis-cores"
    Quando eu criar um produto via POST com nome "Anel Dourado", slug "anel-dourado" e sku "SKU-DOURADO"
    Então o sistema deve retornar o status HTTP 201 Created
    Quando eu adicionar a variação de tamanho "18" com estoque 3 e cor "Dourado" ao produto criado
    Então o sistema deve retornar o status HTTP 201 Created
    Quando eu consultar o detalhe público do produto criado
    Então retornar o status HTTP 200 OK
    E o detalhe do produto deve conter a variação "18" com cor "Dourado" e estoque 3
