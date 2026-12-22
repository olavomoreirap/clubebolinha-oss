package br.com.clubebolinha.arena;

import java.time.Instant;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Fecha a noite que passou de 6 h, com uma última busca até o fim da janela. Roda de 10 em 10 min, quando alguém
 * abre uma tela de Arena ou a /inicio (o back dorme sem visita) e no cron diário. Uma passada por vez.
 */
@Component
public class ArenaCloseJob {

    private static final Logger log = LoggerFactory.getLogger(ArenaCloseJob.class);
    /** Quanto a tela espera; passou disso, o fechamento segue sozinho. */
    private static final long VIEW_WAIT_SECONDS = 3;

    private final ArenaService service;
    private final ArenaFetcher fetcher;
    private CompletableFuture<Void> running = CompletableFuture.completedFuture(null);

    ArenaCloseJob(ArenaService service, ArenaFetcher fetcher) {
        this.service = service;
        this.fetcher = fetcher;
    }

    @Scheduled(fixedDelayString = "PT10M", initialDelayString = "PT1M")
    public void closeExpired() {
        start().join();
    }

    public void closeOnView() {
        try {
            start().get(VIEW_WAIT_SECONDS, TimeUnit.SECONDS);
        } catch (TimeoutException e) {
            log.info("Fechamento de noite vencida ainda em andamento");
        } catch (ExecutionException e) {
            log.warn("Fechamento de noite vencida falhou: {}", e.getCause().getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private synchronized CompletableFuture<Void> start() {
        if (running.isDone()) {
            running = CompletableFuture.runAsync(this::closeNow, Thread::startVirtualThread);
        }
        return running;
    }

    private void closeNow() {
        for (ArenaNight n : service.expired(Instant.now())) {
            try {
                Instant end = n.getCreatedAt().plus(ArenaService.MAX_OPEN);
                fetcher.closeWithFinalFetch(n.getId(), end, end);
            } catch (RuntimeException e) {
                log.warn("Não consegui fechar a noite {}: {}", n.getId(), e.getMessage());
            }
        }
    }
}
