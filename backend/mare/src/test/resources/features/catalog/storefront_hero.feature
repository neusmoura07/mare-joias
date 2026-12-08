# language: pt
Funcionalidade: Banner principal editável da Home (Vitrine)

  Como administrador da loja
  Quero editar os textos e a imagem de fundo do banner da home
  Para manter a vitrine atualizada sem precisar de alterações no código

  Cenário: Visitante consulta o banner padrão da home
    Dado que existe uma configuração padrão do banner da home
    Quando um visitante consultar o banner público da home
    Então a API da vitrine deve retornar o status HTTP 200
    E o banner retornado deve ter a coleção "Coleção 01 · Estado líquido" e o título "Prata em movimento."

  Cenário: Administrador atualiza os textos do banner
    Dado que existe uma configuração padrão do banner da home
    E que estou autenticado na vitrine como administrador
    Quando eu atualizar o banner com a coleção "Coleção 02 · Maré alta", o título "Prata que flui." e o subtítulo "Peças leves para todos os dias."
    Então a API da vitrine deve retornar o status HTTP 200
    E a resposta do banner deve conter a coleção "Coleção 02 · Maré alta" e o título "Prata que flui."
    E o banner na base de dados deve ter o título "Prata que flui."

  Cenário: Cliente comum não pode atualizar o banner
    Dado que existe uma configuração padrão do banner da home
    E que estou autenticado na vitrine como cliente comum
    Quando eu tentar atualizar o banner como cliente comum
    Então a API da vitrine deve recusar a operação com o status HTTP 403

  Cenário: Visitante anónimo não pode atualizar o banner
    Dado que existe uma configuração padrão do banner da home
    Quando um visitante anónimo tentar atualizar o banner
    Então a API da vitrine deve recusar a operação com o status HTTP 403

  Cenário: Administrador envia uma nova imagem de fundo
    Dado que existe uma configuração padrão do banner da home
    E que estou autenticado na vitrine como administrador
    Quando eu enviar uma imagem de fundo válida para o banner
    Então a API da vitrine deve retornar o status HTTP 200
    E o banner na base de dados deve ter a imagem "https://res.cloudinary.com/demo/image/upload/v1234/hero.jpg"

  Cenário: Administrador não pode enviar arquivo inválido como imagem do banner
    Dado que existe uma configuração padrão do banner da home
    E que estou autenticado na vitrine como administrador
    Quando eu enviar um arquivo "image/svg+xml" inválido como imagem do banner
    Então a API da vitrine deve retornar o status HTTP 400
    E a API da vitrine deve retornar a mensagem "Tipo de imagem não permitido. Envie JPEG, PNG ou WEBP"
