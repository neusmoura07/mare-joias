# language: pt
Funcionalidade: Processamento de Webhook de Pagamento

  Como um Gateway de Pagamento Externo
  Quero enviar notificações de mudança de status de pagamento para a API
  Para que o e-commerce atualize o status do pedido do cliente

  Cenário: Atualizar pedido para pago com sucesso
    Dado que existe um pedido com o status "PENDING"
    Quando o gateway enviar um webhook de pagamento com o status "approved" para este pedido
    Então a API de pagamentos deve retornar o status HTTP 200
    E o status do pedido na base de dados deve ser atualizado para "PAID"
    E o pagamento do pedido deve ter sido registado na base de dados
    E uma notificação por e-mail de pagamento confirmado deve ter sido disparada para o cliente

  Cenário: Impedir processamento duplo de pagamento
    Dado que existe um pedido com o status "PAID"
    Quando o gateway enviar um webhook de pagamento com o status "approved" para este pedido
    Então a API de pagamentos deve recusar a operação
    E a API de pagamentos deve retornar o status HTTP 422
    E a API de pagamentos deve retornar uma mensagem de erro informando "Este pedido já foi pago anteriormente"

  Cenário: Pagamento recusado ou cancelado pelo cliente
    Dado que existe um pedido com o status "PENDING"
    Quando o gateway enviar um webhook de pagamento com o status "rejected" para este pedido
    Então a API de pagamentos deve retornar o status HTTP 200
    E o status do pedido na base de dados deve ser atualizado para "CANCELLED"

  Cenário: Rejeitar pagamento aprovado com valor divergente do pedido
    Dado que existe um pedido com o status "PENDING"
    Quando o gateway enviar um webhook de pagamento com o status "approved" e valor "999.99" para este pedido
    Então a API de pagamentos deve retornar o status HTTP 422
    E o status do pedido na base de dados deve ser atualizado para "PENDING"
    E a API de pagamentos deve retornar uma mensagem de erro informando "Valor do pagamento divergente do valor do pedido"

  Cenário: Rejeitar pagamento aprovado com moeda divergente do pedido
    Dado que existe um pedido com o status "PENDING"
    Quando o gateway enviar um webhook de pagamento com o status "approved" e moeda "USD" para este pedido
    Então a API de pagamentos deve retornar o status HTTP 422
    E o status do pedido na base de dados deve ser atualizado para "PENDING"
    E a API de pagamentos deve retornar uma mensagem de erro informando "Moeda do pagamento incompatível com o pedido (esperado BRL)"

  Cenário: Pagamento recusado estorna o estoque uma única vez
    Dado que existe um pedido com o status "PENDING"
    E que o pedido inclui 2 unidades do produto "Anel de Prata" no tamanho "18" com 5 unidades em estoque
    Quando o gateway enviar um webhook de pagamento com o status "rejected" para este pedido
    Então a API de pagamentos deve retornar o status HTTP 200
    E o status do pedido na base de dados deve ser atualizado para "CANCELLED"
    E o estoque do produto "Anel de Prata" no tamanho "18" deve ser de 7 unidades
    Quando o gateway enviar novamente um webhook de pagamento com o status "rejected" para este pedido
    Então a API de pagamentos deve retornar o status HTTP 200
    E o status do pedido na base de dados deve ser atualizado para "CANCELLED"
    E o estoque do produto "Anel de Prata" no tamanho "18" deve ser de 7 unidades

  Cenário: Bloquear aprovação tardia de pedido já cancelado
    Dado que existe um pedido com o status "CANCELLED"
    Quando o gateway enviar um webhook de pagamento com o status "approved" para este pedido
    Então a API de pagamentos deve retornar o status HTTP 422
    E o status do pedido na base de dados deve ser atualizado para "CANCELLED"
    E a API de pagamentos deve retornar uma mensagem de erro informando "Pedido cancelado não pode ser aprovado"

  Cenário: Retornar erro ao receber webhook de um pedido inexistente
    Dado que não existe nenhum pedido com o ID informado
    Quando o gateway enviar um webhook de pagamento com o status "approved" para um pedido inexistente
    Então a API de pagamentos deve retornar o status HTTP 404
    E a API de pagamentos deve retornar uma mensagem de erro informando "Pedido não encontrado"

  Cenário: Recusar webhook com assinatura x-signature inválida ou ausente
    Dado que existe um pedido com o status "PENDING"
    Quando o gateway enviar um webhook de pagamento com assinatura inválida
    Então a API de pagamentos deve retornar o status HTTP 401
    E o status do pedido na base de dados deve ser atualizado para "PENDING"

  Cenário: Atualizar pedido com frete incluído para pago com sucesso
    Dado que existe um pedido com o status "PENDING" no valor total de 10700 centavos incluindo frete de 700 centavos
    Quando o gateway enviar um webhook de pagamento com o status "approved" e valor "107.00" para este pedido
    Então a API de pagamentos deve retornar o status HTTP 200
    E o status do pedido na base de dados deve ser atualizado para "PAID"
    E o pagamento do pedido deve ter sido registado na base de dados

  Cenário: Aceitar reentrega idempotente do mesmo pagamento já confirmado
    Dado que existe um pedido com o status "PENDING"
    Quando o gateway enviar um webhook de pagamento com o status "approved" para este pedido
    Então a API de pagamentos deve retornar o status HTTP 200
    E o status do pedido na base de dados deve ser atualizado para "PAID"
    Quando o gateway enviar novamente um webhook de pagamento com o status "approved" para este pedido
    Então a API de pagamentos deve retornar o status HTTP 200
    E o status do pedido na base de dados deve ser atualizado para "PAID"

  Cenário: Sincronizar pagamento aprovado via endpoint autenticado pelo dono do pedido
    Dado que existe um pedido com o status "PENDING" no valor total de 10700 centavos incluindo frete de 700 centavos
    Quando o dono do pedido sincronizar o pagamento aprovado no valor "107.00"
    Então a API de pagamentos deve retornar o status HTTP 200
    E o status do pedido na base de dados deve ser atualizado para "PAID"

  Cenário: Bloquear sincronização de pagamento de pedido pertencente a outro cliente
    Dado que existe um pedido com o status "PENDING"
    Quando outro cliente autenticado tentar sincronizar o pagamento deste pedido
    Então a API de pagamentos deve retornar o status HTTP 403
    E o status do pedido na base de dados deve ser atualizado para "PENDING"
