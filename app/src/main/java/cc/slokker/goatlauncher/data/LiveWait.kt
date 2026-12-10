package cc.slokker.goatlauncher.data

/**
 * A espera longa por mudanças na conta (`GET /api/launcher/wait?account_rev=…&device_rev=…`): o servidor segura o pedido
 * até o site (ou outra TV) gravar, ou até haver um pedido de imagem do ecrã (200), ou até 55 s (204, pede-se de novo).
 * As mesmas regras da GoatTV (o LiveWait dela).
 */
object LiveWait {
    /** O tempo de leitura do pedido: o servidor responde aos 55 s, com folga para a rede. */
    const val READ_TIMEOUT_MS = 70_000L

    enum class Next {
        /** 200: mudou alguma coisa (as revisões, ou um pedido de imagem). */
        CHANGED,
        /** 204: nada nos 55 s; pede-se logo outra vez. */
        AGAIN,
        /** 401/403: sem sessão (até voltar a ligar); 404: servidor antigo (fica como antes). */
        STOP,
        /** Outro erro ou sem rede: tenta de novo daqui a [retryDelayMs]. */
        RETRY,
    }

    fun next(status: Int): Next = when (status) {
        200 -> Next.CHANGED
        204 -> Next.AGAIN
        401, 403, 404 -> Next.STOP
        else -> Next.RETRY
    }

    /** Depois de [failures] erros seguidos (1 = o primeiro): 5 s, 30 s, depois 2 min, cada um com ±20 % ([random] em 0..1). */
    fun retryDelayMs(failures: Int, random: Double): Long {
        val base = when {
            failures <= 1 -> 5_000L
            failures == 2 -> 30_000L
            else -> 120_000L
        }
        return (base * (0.8 + 0.4 * random.coerceIn(0.0, 1.0))).toLong()
    }
}
