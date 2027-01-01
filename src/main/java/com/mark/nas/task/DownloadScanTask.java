package com.mark.nas.task;

import com.mark.nas.service.DownloadArchiveService;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 下载目录定时扫描任务
 * 规则：应用启动延迟执行首次任务；之后对齐整 30 秒执行一次（:00, :30）
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DownloadScanTask {

    /**
     * 核心线程数（单线程串行执行，避免多轮扫描冲突）
     */
    private static final int CORE_POOL_SIZE = 1;

    /**
     * 首次启动延迟时间（秒）
     */
    private static final long INITIAL_DELAY_SECONDS = 5L;

    /**
     * 对齐周期秒数（每 20 秒：00, 20, 40）
     */
    private static final int ALIGN_INTERVAL_SECONDS = 20;

    /**
     * 优雅停机等待超时时间（秒）
     */
    private static final long SHUTDOWN_TIMEOUT_SECONDS = 1L;

    private ScheduledExecutorService scanExecutor;

    private final DownloadArchiveService downloadArchiveService;

    @PostConstruct
    public void init() {
        ThreadFactory threadFactory = new NamedThreadFactory("字幕下载");
        RejectedExecutionHandler rejectedHandler = new ThreadPoolExecutor.CallerRunsPolicy();
        ScheduledThreadPoolExecutor executor = new ScheduledThreadPoolExecutor(
                CORE_POOL_SIZE,
                threadFactory,
                rejectedHandler
        );
        executor.setRemoveOnCancelPolicy(true);
        this.scanExecutor = executor;

        // 1. 首次启动延迟 INITIAL_DELAY_SECONDS 秒执行一次
        this.scanExecutor.schedule(
                this::runInitialTask,
                INITIAL_DELAY_SECONDS,
                TimeUnit.SECONDS
        );

        // 2. 安排后续按整 30 秒（:00, :30）循环调度
        scheduleNextAlignedRun();
    }

    /**
     * 启动后延迟执行的首次任务
     */
    private void runInitialTask() {
        executeSafe("首次启动任务");
    }

    /**
     * 计算距离下一个整 30 秒时间点（如 14:00:00, 14:00:15）的延迟并注册下一次调度
     */
    private void scheduleNextAlignedRun() {
        if (Objects.isNull(scanExecutor) || scanExecutor.isShutdown()) {
            return;
        }
        long delayMillis = computeDelayToNextThirtySecondsMillis(LocalDateTime.now());
        this.scanExecutor.schedule(() -> {
            try {
                executeSafe("整" + ALIGN_INTERVAL_SECONDS + "秒定时任务");
            } finally {
                // 每次执行完毕后再计算下一次整 30 秒时间点，防止单次耗时过长导致重叠
                scheduleNextAlignedRun();
            }
        }, delayMillis, TimeUnit.MILLISECONDS);
    }

    /**
     * 计算当前时间到下一个整 30 秒整纳秒（如 14:00:00, 14:00:30）的毫秒差
     */
    static long computeDelayToNextThirtySecondsMillis(LocalDateTime now) {
        LocalDateTime truncatedSecond = now.truncatedTo(ChronoUnit.SECONDS);
        int second = truncatedSecond.getSecond();
        int remainder = second % ALIGN_INTERVAL_SECONDS;
        int secondsToAdd = (remainder == 0 && now.getNano() == 0)
                ? ALIGN_INTERVAL_SECONDS
                : (ALIGN_INTERVAL_SECONDS - remainder);

        LocalDateTime nextRunTime = truncatedSecond.plusSeconds(secondsToAdd);
        long delayMillis = Duration.between(now, nextRunTime).toMillis();
        return Math.max(delayMillis, 0L);
    }

    private void executeSafe(String triggerSource) {
        try {

            downloadArchiveService.startTask(triggerSource);

        } catch (Exception e) {
            // 必须捕获异常，防止单次异常中断后续调度
            log.error("[{}] 执行定时任务失败，原因：{}", triggerSource, e.getMessage());
        }
    }

    @PreDestroy
    public void destroy() {
        if (Objects.isNull(scanExecutor)) {
            return;
        }
        scanExecutor.shutdown();
        try {
            if (!scanExecutor.awaitTermination(SHUTDOWN_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                scanExecutor.shutdownNow();
            }
        } catch (InterruptedException e) {
            scanExecutor.shutdownNow();
            Thread.currentThread().interrupt();
            log.warn("关闭下载目录扫描线程池时被中断", e);
        }
    }

    /**
     * 自定义具名线程工厂，便于问题排查与线程监控
     */
    private static final class NamedThreadFactory implements ThreadFactory {

        private final String poolName;
        private final AtomicInteger threadSeq = new AtomicInteger(1);

        private NamedThreadFactory(String poolName) {
            this.poolName = Objects.requireNonNull(poolName, "poolName 不能为 null");
        }

        @Override
        public Thread newThread(@NonNull Runnable runnable) {
            Thread thread = new Thread(runnable, poolName + "-ThreadPool-" + threadSeq.getAndIncrement());
            thread.setDaemon(false);
            return thread;
        }
    }
}