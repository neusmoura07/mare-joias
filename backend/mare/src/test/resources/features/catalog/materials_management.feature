# language: pt
Funcionalidade: Gestão de Materiais de Joias
  Como um administrador ou visitante do e-commerce
  Quero listar e gerenciar os materiais disponíveis para os produtos
  Para que o catálogo mantenha um padrão consistente de materiais

  Cenário: Listagem pública de apenas materiais ativos
    Dado que existe um material ativo com nome "Prata 925" e slug "prata-925-pub"
    Dado que existe um material inativo com nome "Latão" e slug "latao-inativo"
    Quando um visitante aceder à listagem pública de materiais
    Então a resposta de materiais deve retornar status HTTP 200
    E a lista de materiais deve conter apenas o material "Prata 925"

  Cenário: Administrador lista todos os materiais, incluindo os inativos
    Dado que estou autenticado na API como administrador de materiais
    Dado que existe um material ativo com nome "Prata 925" e slug "prata-925-admin"
    Dado que existe um material inativo com nome "Ouro 18k" e slug "ouro-18k-admin"
    Quando eu listar todos os materiais como administrador
    Então a resposta de materiais deve retornar status HTTP 200
    E a lista de materiais deve conter o material inativo "Ouro 18k"

  Cenário: Administrador cria um material e recebe o contrato MaterialResponseDTO
    Dado que estou autenticado na API como administrador de materiais
    Quando eu criar um material via POST com nome "Aço Inox" e slug "aco-inox-bdd"
    Então a resposta de materiais deve retornar status HTTP 201
    E a resposta do material criado deve conter o contrato MaterialResponseDTO com nome "Aço Inox" e slug "aco-inox-bdd"

  Cenário: Administrador desativa e reativa um material
    Dado que estou autenticado na API como administrador de materiais
    Dado que existe um material ativo com nome "Banho de Ouro" e slug "banho-de-ouro-bdd"
    Quando eu desativar o material criado
    Então a resposta de materiais deve retornar status HTTP 204
    E o material criado deve estar inativo
    Quando eu reativar o material criado
    Então a resposta de materiais deve retornar status HTTP 204
    E o material criado deve estar ativo

  Cenário: Bloqueio de criação e desativação de material por cliente comum
    Dado que estou autenticado na API de materiais como cliente comum CUSTOMER
    Dado que existe um material ativo com nome "Ródio Branco" e slug "rodio-branco-bdd"
    Quando eu tentar desativar o material criado como cliente comum
    Então a resposta de materiais deve retornar status HTTP 403
