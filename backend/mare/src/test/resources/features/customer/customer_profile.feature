# language: pt
Funcionalidade: Gerenciamento de Perfil e Endereços do Cliente

  Cenário: Bloqueio de excesso de endereços
    Dado que o cliente "Maria Oliveira" já possui 3 endereços cadastrados
    Quando o sistema tentar adicionar um quarto endereço com CEP "01000-000"
    Então o sistema deve recusar a adição do endereço
    E retornar uma mensagem de erro informando limite máximo de endereços

  Cenário: Listar apenas os endereços do cliente autenticado
    Dado que o cliente "Ana" com e-mail "ana@teste.com" possui o endereço "01000-000" na rua "Rua das Flores"
    E que o cliente "Bruno" com e-mail "bruno@teste.com" possui o endereço "02000-000" na rua "Rua do Outro"
    Quando eu listar os meus endereços autenticado como "ana@teste.com"
    Então a API de clientes deve retornar o status 200
    E a lista deve conter apenas o endereço "Rua das Flores" com CEP "01000-000"

  Cenário: Remover o próprio endereço com sucesso
    Dado que o cliente "Ana" com e-mail "ana@teste.com" possui o endereço "01000-000" na rua "Rua das Flores"
    Quando eu remover o meu endereço autenticado como "ana@teste.com"
    Então a API de clientes deve retornar o status 204
    E o endereço do cliente "ana@teste.com" deve ser removido da base de dados

  Cenário: Bloquear remoção de endereço de outro cliente (IDOR)
    Dado que o cliente "Ana" com e-mail "ana@teste.com" possui o endereço "01000-000" na rua "Rua das Flores"
    E que o cliente "Bruno" com e-mail "bruno@teste.com" possui o endereço "02000-000" na rua "Rua do Outro"
    Quando eu tentar remover o endereço do cliente "ana@teste.com" autenticado como "bruno@teste.com"
    Então a API de clientes deve retornar o status 403
    E o endereço do cliente "ana@teste.com" não deve ser removido da base de dados

  Cenário: Atualizar o perfil do cliente com sucesso
    Dado que existe um cliente com ID válido e nome "João"
    Quando eu enviar um pedido PUT para alterar o nome para "João Atualizado"
    Então o sistema deve atualizar o cliente e retornar o status 204