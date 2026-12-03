package br.com.marejoias.infra.ratelimit;

/**
 * Abstração de armazenamento das janelas de rate limit.
 *
 * <p>Desacopla o algoritmo/janela da implementação em memória, permitindo
 * substituir por um backend distribuído (ex.: Redis) sem alterar o serviço ou o
 * filtro.</p>
 */
public interface RateLimitStore {

    /**
     * Tenta consumir uma requisição para a chave informada.
     *
     * @param key          identificador da janela (normalmente o IP do cliente)
     * @param limit        máximo de requisições permitidas na janela
     * @param windowMillis duração da janela em milissegundos
     * @return {@code true} quando a requisição é permitida
     */
    boolean tryAcquire(String key, int limit, long windowMillis);

    /**
     * Remove todas as janelas rastreadas.
     */
    void reset();

    /**
     * Quantidade de chaves atualmente rastreadas (para métricas/testes).
     */
    int trackedKeys();
}
