# language: pt
Funcionalidade: Sistema de Cupons de Desconto
  Como administrador da loja e cliente autenticado
  Quero gerenciar cupons e validar descontos no servidor
  Para oferecer promoções seguras e controlar as regras de uso

  Cenário: Administrador cria e lista um cupom no painel
    Dado que estou autenticado na API como administrador de cupons
    Quando eu criar um cupom via POST com código "bemvindo10" tipo "PERCENTAGE" valor 10 primeira compra e ativo
    Então a API de cupons deve retornar o status HTTP 201
    E a resposta do cupom deve conter o código "BEMVINDO10" e tipo "PERCENTAGE"
    Quando eu listar os cupons via GET administrativo
    Então a API de cupons deve retornar o status HTTP 200
    E a lista de cupons deve conter o código "BEMVINDO10"

  Cenário: Cliente comum é bloqueado ao acessar o painel de cupons
    Dado que estou autenticado na API de cupons como cliente comum "cliente-bloqueado@teste.com"
    Quando eu tentar acessar a listagem administrativa de cupons
    Então a API de cupons deve retornar o status HTTP 403

  Cenário: Cliente com primeira compra valida cupom com sucesso
    Dado que existe um cupom "BEMVINDO10" do tipo "PERCENTAGE" com valor 10 válido apenas para a primeira compra
    E que estou autenticado na API de cupons como cliente "novo-cliente@teste.com" sem pedidos anteriores
    Quando eu validar o cupom "bemvindo10" para um subtotal de 10000 centavos
    Então a API de cupons deve retornar o status HTTP 200
    E a resposta da validação de cupom deve indicar desconto de 1000 centavos

  Cenário: Cupom de primeira compra é rejeitado quando o cliente já possui pedido anterior
    Dado que existe um cupom "PRIMEIRA10" do tipo "PERCENTAGE" com valor 10 válido apenas para a primeira compra
    E que estou autenticado na API de cupons como cliente "cliente-antigo@teste.com" com um pedido anterior não cancelado
    Quando eu validar o cupom "primeira10" para um subtotal de 10000 centavos
    Então a API de cupons deve retornar o status HTTP 422
    E a resposta da validação de cupom deve conter a mensagem "Este cupom é válido apenas para a primeira compra."
